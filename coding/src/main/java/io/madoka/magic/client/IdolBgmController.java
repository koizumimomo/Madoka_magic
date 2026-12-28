package io.madoka.magic.client;

import io.madoka.magic.MadokaMagic;
import io.madoka.magic.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLPaths;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * 偶像魔法少女与偶像魔女战的 BGM 控制：
 * 偶像变身后循环播放主题曲；进入偶像魔女结界维度时切换为战斗曲。
 * 使用 MUSIC 音源（跟随游戏音乐音量），播放时压低原版背景音乐。
 */
@Mod.EventBusSubscriber(modid = MadokaMagic.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class IdolBgmController {
    private static final float BASE_VOLUME = 0.8F;
    private static final ResourceLocation IDOL_WITCH_DIMENSION =
            ResourceLocation.fromNamespaceAndPath(MadokaMagic.MODID, "witch_idol");
    private static final Path CONFIG_FILE = FMLPaths.CONFIGDIR.get().resolve("madoka_magic-idol-bgm.txt");

    private enum Track {
        TRANSFORM(ModSounds.IDOL_TRANSFORM_MUSIC),
        WITCH_BATTLE(ModSounds.IDOL_WITCH_BATTLE_MUSIC);

        final net.minecraftforge.registries.RegistryObject<SoundEvent> sound;

        Track(net.minecraftforge.registries.RegistryObject<SoundEvent> sound) {
            this.sound = sound;
        }
    }

    private static boolean loaded;
    private static boolean enabled = true;
    private static Track current;
    private static LoopingSound active;
    private static final List<LoopingSound> fading = new ArrayList<>();
    private static int suppressTimer;

    private IdolBgmController() {
    }

    private static void ensureLoaded() {
        if (loaded) {
            return;
        }
        loaded = true;
        try {
            if (Files.exists(CONFIG_FILE)) {
                enabled = !Files.readString(CONFIG_FILE).trim().equalsIgnoreCase("off");
            }
        } catch (Throwable ignored) {
            // 读取失败时默认开启。
        }
    }

    private static void save() {
        try {
            Files.createDirectories(CONFIG_FILE.getParent());
            Files.writeString(CONFIG_FILE, enabled ? "on" : "off");
        } catch (Throwable ignored) {
            // 配置持久化失败不影响本次播放。
        }
    }

    public static boolean isEnabled() {
        ensureLoaded();
        return enabled;
    }

    public static void toggleEnabled() {
        ensureLoaded();
        enabled = !enabled;
        save();
    }

    public static boolean isPlaying() {
        return active != null && current != null && !active.isStopped();
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        if (client != null) {
            tick(client);
        }
    }

    private static void tick(Minecraft client) {
        if (client.player == null || client.level == null) {
            clear(client);
            return;
        }
        ensureLoaded();
        Track desired = desiredTrack(client);
        if (desired != current) {
            if (active != null) {
                active.fadeOut();
                fading.add(active);
                active = null;
            }
            current = desired;
            if (current != null) {
                LoopingSound sound = new LoopingSound(current.sound.get(), SoundSource.MUSIC, BASE_VOLUME);
                active = sound;
                client.getSoundManager().play(sound);
                client.getMusicManager().stopPlaying();
                suppressTimer = 100;
            }
        }
        Iterator<LoopingSound> iterator = fading.iterator();
        while (iterator.hasNext()) {
            if (iterator.next().isStopped()) {
                iterator.remove();
            }
        }
        if (current != null) {
            if (--suppressTimer <= 0) {
                client.getMusicManager().stopPlaying();
                suppressTimer = 100;
            }
        } else {
            suppressTimer = 0;
        }
    }

    private static void clear(Minecraft client) {
        if (active != null) {
            active.fadeOut();
            fading.add(active);
            active = null;
        }
        for (LoopingSound sound : fading) {
            try {
                client.getSoundManager().stop(sound);
            } catch (Throwable ignored) {
            }
        }
        fading.clear();
        current = null;
        suppressTimer = 0;
    }

    private static Track desiredTrack(Minecraft client) {
        if (client.level.dimension().location().equals(IDOL_WITCH_DIMENSION)) {
            return Track.WITCH_BATTLE;
        }
        if (!enabled || client.player.isSpectator() || !client.player.isAlive()) {
            return null;
        }
        return idolTransformBgmAllowed() ? Track.TRANSFORM : null;
    }

    /** 偶像信息页是否可见（已签约偶像且尚未魔女化）。 */
    public static boolean idolPageVisible() {
        return ClientMadokaState.isContracted() && !ClientMadokaState.isWitchPath()
                && "idol".equals(ClientMadokaState.getThemeId());
    }

    /** 是否满足播放偶像变身主题曲的条件。 */
    public static boolean idolTransformBgmAllowed() {
        return ClientMadokaState.isContracted() && !ClientMadokaState.isWitchPath()
                && ClientMadokaState.isTransformed() && "idol".equals(ClientMadokaState.getThemeId());
    }

    private static final class LoopingSound extends AbstractTickableSoundInstance {
        private static final float FADE_STEP = 0.05F;
        private final float baseVolume;
        private float fade;
        private boolean fadingOut;

        LoopingSound(SoundEvent event, SoundSource source, float baseVolume) {
            super(event, source, RandomSource.create());
            this.baseVolume = baseVolume;
            this.looping = true;
            this.relative = true;
            this.attenuation = SoundInstance.Attenuation.NONE;
            // 首次播放时音量为 0 会被 SoundEngine 当作“音量零”直接跳过且不再重试，因此从一级淡入起步。
            this.fade = FADE_STEP;
            this.volume = baseVolume * fade;
            this.pitch = 1.0F;
            this.x = 0.0D;
            this.y = 0.0D;
            this.z = 0.0D;
            this.delay = 0;
        }

        void fadeOut() {
            fadingOut = true;
        }

        @Override
        public void tick() {
            if (fadingOut) {
                fade = Math.max(0.0F, fade - FADE_STEP);
            } else {
                fade = Math.min(1.0F, fade + FADE_STEP);
            }
            this.volume = baseVolume * fade;
            if (fadingOut && fade <= 0.0F) {
                stop();
            }
        }
    }
}
