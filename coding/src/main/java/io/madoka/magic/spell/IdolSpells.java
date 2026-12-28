package io.madoka.magic.spell;

import io.madoka.magic.MadokaMagic;
import io.madoka.magic.data.PlayerMadokaData;
import io.madoka.magic.faction.Faction;
import io.madoka.magic.network.MadokaNetwork;
import io.madoka.magic.registry.ModParticles.Idol;
import io.madoka.magic.util.MadokaMath;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.DoubleConsumer;

/**
 * 偶像系：常驻被动「聚光」「注视」「喝彩」，主动「华彩乐章」与「谢幕」。
 */
@Mod.EventBusSubscriber(modid = MadokaMagic.MODID)
public final class IdolSpells {
    private static final String THEME = "idol";
    private static final String SPOTLIGHT = "idol_spotlight";
    private static final String GAZE = "idol_gaze";
    private static final String CHEER = "idol_cheer";
    private static final String CADENZA = "idol_cadenza";
    private static final String FINALE = "idol_finale";
    private static final UUID GAZE_ATTACK = UUID.fromString("f3a5c9de-1c2b-4a7e-9d41-6b8f0e2a5c71");
    private static final UUID GAZE_ARMOR = UUID.fromString("a1d7e3b2-5f4c-4d8a-b2e6-9c0f1a3d5e72");
    private static final UUID GAZE_TOUGHNESS = UUID.fromString("c4b8f2a6-7d1e-4c3b-8a5f-2e9d0b1c3f73");
    private static final int DEFAULT_STAT_CAP = 10;
    private static final int DEFAULT_AUDIENCE_CAP = 20;
    private static final int DEFAULT_MAX_CHEER = 100;

    private static final class Cadenza {
        final ServerLevel level;
        final SpellDefinition definition;
        final SpellCasting.Cast cast;
        int wave;
        long nextTick;

        Cadenza(ServerLevel level, SpellDefinition definition, SpellCasting.Cast cast) {
            this.level = level;
            this.definition = definition;
            this.cast = cast;
        }
    }

    private static final class IdolState {
        int viewers;
        int audience;
        int appliedViewers = -1;
        int cheer;
        long nextGazeCheck;
        Cadenza cadenza;
    }

    private static final Map<UUID, IdolState> STATES = new HashMap<>();

    private IdolSpells() {
    }

    private static String id(String name) {
        return MadokaMagic.MODID + ":" + name;
    }

    static void registerEffects() {
        SpellCasting.registerEffect(id(CADENZA), IdolSpells::cadenza);
        SpellCasting.registerEffect(id(FINALE), IdolSpells::finale);
        SpellEffects.registerPassive(id(SPOTLIGHT), new SpellEffects.PassiveEffect() {});
        SpellEffects.registerPassive(id(GAZE), new SpellEffects.PassiveEffect() {});
        SpellEffects.registerPassive(id(CHEER), new SpellEffects.PassiveEffect() {});
    }

    /** 当前计入属性加成的注视者数量（受注视被动的上限限制）。 */
    public static int viewersFor(ServerPlayer player) {
        IdolState state = STATES.get(player.getUUID());
        return state == null ? 0 : state.viewers;
    }

    /** 当前计入喝彩与终章加成的观众数量（软上限 20）。 */
    public static int audienceFor(ServerPlayer player) {
        IdolState state = STATES.get(player.getUUID());
        return state == null ? 0 : state.audience;
    }

    /** 当前喝彩值。 */
    public static int cheerFor(ServerPlayer player) {
        IdolState state = STATES.get(player.getUUID());
        return state == null ? 0 : state.cheer;
    }

    public static int maxCheer() {
        SpellDefinition cheer = SpellRegistry.get(CHEER);
        int configured = cheer == null ? 0 : (int) cheer.parameter("max_cheer");
        return configured > 0 ? configured : DEFAULT_MAX_CHEER;
    }

    public static int viewerSoftCap() {
        SpellDefinition cheer = SpellRegistry.get(CHEER);
        int configured = cheer == null ? 0 : (int) cheer.parameter("viewer_soft_cap");
        return configured > 0 ? configured : DEFAULT_AUDIENCE_CAP;
    }

    /** 注视被动带来的造成伤害倍率（1.0 = 无加成）。 */
    public static double gazeDamageMultiplier(Player player) {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return 1.0D;
        }
        IdolState state = STATES.get(serverPlayer.getUUID());
        if (state == null || state.viewers <= 0) {
            return 1.0D;
        }
        SpellDefinition gaze = SpellRegistry.get(GAZE);
        if (gaze == null) {
            return 1.0D;
        }
        int max = Math.max(1, (int) gaze.parameter("max_viewers"));
        return 1.0D + Math.min(max, state.viewers) * gaze.parameter("damage_per_viewer");
    }

    /** 把当前喝彩推送给自己（登录、重生或定时同步）。 */
    public static void syncCheer(ServerPlayer player) {
        IdolState state = STATES.get(player.getUUID());
        MadokaNetwork.IdolCheer.send(player, state == null ? 0 : state.cheer, maxCheer(), 0);
    }

    public static void clear(ServerPlayer player) {
        IdolState removed = STATES.remove(player.getUUID());
        setModifier(player, Attributes.ATTACK_DAMAGE, GAZE_ATTACK, 0.0D);
        setModifier(player, Attributes.ARMOR, GAZE_ARMOR, 0.0D);
        setModifier(player, Attributes.ARMOR_TOUGHNESS, GAZE_TOUGHNESS, 0.0D);
        if (removed != null) {
            MadokaNetwork.IdolCheer.send(player, 0, maxCheer(), -removed.cheer);
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) {
            return;
        }
        PlayerMadokaData data = PlayerMadokaData.of(player);
        if (!data.isTransformed() || !THEME.equals(data.getThemeId())) {
            if (STATES.containsKey(player.getUUID())) {
                clear(player);
            }
            return;
        }
        long now = player.level().getGameTime();
        IdolState state = STATES.computeIfAbsent(player.getUUID(), key -> new IdolState());
        SpellDefinition gaze = SpellRegistry.get(GAZE);
        long interval = gaze == null ? 5L : Math.max(1L, (long) gaze.parameter("update_interval_ticks"));
        if (now >= state.nextGazeCheck) {
            state.nextGazeCheck = now + interval;
            refreshGaze(player, state, gaze);
        }
        Cadenza cadenza = state.cadenza;
        if (cadenza != null) {
            if (player.level() != cadenza.level || !player.isAlive() || player.isSpectator()) {
                state.cadenza = null;
            } else if (now >= cadenza.nextTick) {
                performWave(player, state, cadenza);
            }
        }
    }

    private static void refreshGaze(ServerPlayer idol, IdolState state, SpellDefinition gaze) {
        int[] counts = countViewers(idol, gaze);
        state.audience = counts[1];
        applyGaze(idol, state, gaze, counts[0]);
    }

    /** 返回 {计入属性加成的注视者数, 计入技能/喝彩的观众数}。 */
    private static int[] countViewers(ServerPlayer idol, SpellDefinition gaze) {
        double range = gaze == null || gaze.parameter("range") <= 0.0D ? 24.0D : gaze.parameter("range");
        double angle = gaze == null || gaze.parameter("angle_degrees") <= 0.0D ? 80.0D : gaze.parameter("angle_degrees");
        double cosine = Math.cos(Math.toRadians(Math.min(180.0D, angle) / 2.0D));
        int statCap = gaze == null ? DEFAULT_STAT_CAP : defaultPositive((int) gaze.parameter("max_viewers"), DEFAULT_STAT_CAP);
        int audienceCap = viewerSoftCap();
        int limit = Math.max(statCap, audienceCap);
        AABB box = idol.getBoundingBox().inflate(range);
        int total = 0;
        for (LivingEntity entity : idol.serverLevel().getEntitiesOfClass(LivingEntity.class, box,
                e -> e != idol && e.isAlive() && !e.isSpectator() && !e.isInvisible()
                        && e.distanceToSqr(idol) <= range * range)) {
            if (sees(entity, idol, cosine)) {
                total++;
                if (total >= limit) {
                    break;
                }
            }
        }
        return new int[] {Math.min(total, statCap), Math.min(total, audienceCap)};
    }

    private static int defaultPositive(int value, int fallback) {
        return value > 0 ? value : fallback;
    }

    static boolean sees(LivingEntity viewer, LivingEntity target, double cosine) {
        if (viewer == target || !viewer.isAlive() || viewer.isSpectator() || viewer.isInvisible()) {
            return false;
        }
        if (!viewer.hasLineOfSight(target)) {
            return false;
        }
        if (viewer instanceof Mob mob && mob.getTarget() == target) {
            return true;
        }
        Vec3 to = target.getEyePosition().subtract(viewer.getEyePosition());
        double length = to.length();
        if (length < 0.01D) {
            return false;
        }
        Vec3 look = viewer.getViewVector(1.0F);
        if (look.lengthSqr() < 1.0E-6D) {
            return false;
        }
        return look.normalize().dot(to.scale(1.0D / length)) >= cosine;
    }

    private static void applyGaze(ServerPlayer player, IdolState state, SpellDefinition gaze, int viewers) {
        int max = gaze == null ? 0 : Math.max(0, (int) gaze.parameter("max_viewers"));
        int applied = Math.min(viewers, max);
        state.viewers = applied;
        if (applied == state.appliedViewers) {
            return;
        }
        state.appliedViewers = applied;
        double attack = gaze == null ? 0.0D : applied * gaze.parameter("attack_per_viewer");
        double armor = gaze == null ? 0.0D : applied * gaze.parameter("armor_per_viewer");
        double toughness = gaze == null ? 0.0D : applied * gaze.parameter("toughness_per_viewer");
        setModifier(player, Attributes.ATTACK_DAMAGE, GAZE_ATTACK, attack);
        setModifier(player, Attributes.ARMOR, GAZE_ARMOR, armor);
        setModifier(player, Attributes.ARMOR_TOUGHNESS, GAZE_TOUGHNESS, toughness);
    }

    private static void setModifier(ServerPlayer player, Attribute attribute, UUID id, double amount) {
        var instance = player.getAttribute(attribute);
        if (instance == null) {
            return;
        }
        var existing = instance.getModifier(id);
        if (existing != null && existing.getAmount() == amount) {
            return;
        }
        if (existing != null) {
            instance.removeModifier(id);
        }
        if (amount != 0.0D) {
            instance.addTransientModifier(new AttributeModifier(id, "madoka_magic:idol_gaze", amount,
                    AttributeModifier.Operation.ADDITION));
        }
    }

    /** 华彩乐章：小音符两波 → 中音符三波 → 终章大范围，命中敌人时按观众数积攒喝彩。 */
    private static int cadenza(ServerPlayer caster, SpellDefinition definition, DoubleConsumer reward) {
        ServerLevel level = caster.serverLevel();
        long now = level.getGameTime();
        IdolState state = STATES.computeIfAbsent(caster.getUUID(), key -> new IdolState());
        SpellDefinition gaze = SpellRegistry.get(GAZE);
        long interval = gaze == null ? 5L : Math.max(1L, (long) gaze.parameter("update_interval_ticks"));
        state.nextGazeCheck = now + interval;
        refreshGaze(caster, state, gaze);
        Cadenza cadenza = new Cadenza(level, definition, SpellCasting.executing(caster));
        cadenza.wave = 0;
        cadenza.nextTick = now;
        state.cadenza = cadenza;
        performWave(caster, state, cadenza);
        return SpellCasting.RESULT_SUCCESS;
    }

    private static void performWave(ServerPlayer caster, IdolState state, Cadenza cadenza) {
        SpellDefinition definition = cadenza.definition;
        ServerLevel level = cadenza.level;
        int smallWaves = Math.max(1, (int) definition.parameter("small_waves"));
        int mediumWaves = Math.max(0, (int) definition.parameter("medium_waves"));
        int index = cadenza.wave;
        boolean finalWave = index >= smallWaves + mediumWaves;
        boolean mediumWave = !finalWave && index >= smallWaves;
        double radius;
        double ratio;
        if (finalWave) {
            radius = positive(definition.parameter("final_radius"), 7.5D);
            ratio = positive(definition.parameter("final_ratio"), 1.75D);
        } else if (mediumWave) {
            radius = positive(definition.parameter("medium_radius"), 3.5D);
            ratio = positive(definition.parameter("medium_ratio"), 0.75D);
        } else {
            radius = positive(definition.parameter("small_radius"), 3.0D);
            ratio = positive(definition.parameter("small_ratio"), 0.45D);
        }
        double vertical = positive(definition.parameter("vertical_reach"), 2.5D);
        double scaledRadius = SpellCasting.range(radius);
        double attack = caster.getAttributeValue(Attributes.ATTACK_DAMAGE);
        double base = attack * ratio;
        if (finalWave) {
            int viewers = Math.min(viewerSoftCap(), Math.max(state.audience, 0));
            base += viewers * definition.parameter("final_per_viewer");
        }
        float damage = (float) MadokaMath.finalDamage(caster, base);
        var damageSource = MadokaDamage.magicBurst(caster, cadenza.cast);
        boolean hit = false;
        for (LivingEntity target : waveTargets(caster, scaledRadius, vertical)) {
            hit |= target.hurt(damageSource, damage);
        }
        if (hit) {
            SpellDefinition cheer = SpellRegistry.get(CHEER);
            double perViewer = cheer == null ? 1.0D : cheer.parameter("cheer_per_viewer");
            if (perViewer > 0.0D) {
                addCheer(caster, (int) Math.round(state.audience * perViewer));
            }
        }
        PlayerMadokaData waveData = PlayerMadokaData.of(caster);
        boolean witch = waveData.isWitchPath();
        boolean half = !witch && waveData.isHalfWitch();
        Idol finaleFx = witch ? Idol.WITCH_FINALE : half ? Idol.HALF_FINALE : Idol.FINALE;
        Idol petalFx = witch ? Idol.WITCH_PETAL : half ? Idol.HALF_PETAL : Idol.PETAL;
        Idol applauseFx = witch ? Idol.WITCH_APPLAUSE : half ? Idol.HALF_APPLAUSE : Idol.APPLAUSE;
        MadokaNetwork.IdolWaveFx.send(caster, caster.getX(), caster.getY(), caster.getZ(),
                (float) scaledRadius, index, finalWave, witch || half, finalWave ? 26 : 18);
        if (finalWave) {
            spawnScaled(level, finaleFx,
                    caster.position().add(0.0D, 0.06D, 0.0D), scaledRadius / 4.6D);
            scatter(level, petalFx,
                    caster.position().add(0.0D, 1.1D, 0.0D), 20, 0.42D, 0.10D);
            scatter(level, applauseFx,
                    caster.position().add(0.0D, 1.2D, 0.0D), 12, 0.30D, 0.08D);
            play(level, caster, SoundEvents.NOTE_BLOCK_BELL.value(), 0.9F, 0.6F);
            play(level, caster, SoundEvents.BEACON_ACTIVATE, 0.8F, 1.15F);
        } else {
            double noteRadius = scaledRadius * 0.8D;
            ringNotes(level, caster.position(), noteRadius, mediumWave ? 18 : 12);
            scatter(level, applauseFx,
                    caster.position().add(0.0D, 1.0D, 0.0D), mediumWave ? 6 : 4, 0.22D, 0.06D);
            if (mediumWave) {
                play(level, caster, SoundEvents.NOTE_BLOCK_GUITAR.value(), 0.75F, 0.9F + 0.12F * (index - smallWaves));
            } else {
                play(level, caster, SoundEvents.NOTE_BLOCK_CHIME.value(), 0.75F, 1.2F + 0.12F * index);
            }
        }
        cadenza.wave = index + 1;
        int total = smallWaves + mediumWaves + 1;
        if (cadenza.wave >= total) {
            state.cadenza = null;
            return;
        }
        int next = cadenza.wave;
        long delay;
        if (next < smallWaves) {
            delay = ticks(definition, "small_interval_ticks", 4.0D);
        } else if (next < smallWaves + mediumWaves) {
            delay = ticks(definition, "medium_interval_ticks", 6.0D);
        } else {
            delay = ticks(definition, "final_delay_ticks", 10.0D);
        }
        cadenza.nextTick = level.getGameTime() + Math.max(1L, delay);
    }

    /** 谢幕：大范围爆发，每点喝彩都会提高基础伤害，施放后清空喝彩并拉开幕布。 */
    private static int finale(ServerPlayer caster, SpellDefinition definition, DoubleConsumer reward) {
        ServerLevel level = caster.serverLevel();
        PlayerMadokaData data = PlayerMadokaData.of(caster);
        IdolState state = STATES.computeIfAbsent(caster.getUUID(), key -> new IdolState());
        int cheer = Math.max(0, state.cheer);
        double base = definition.parameter("damage") + cheer * definition.parameter("cheer_damage_per_point");
        double radius = SpellCasting.range(positive(definition.parameter("radius"), 12.0D));
        double vertical = positive(definition.parameter("vertical_reach"), 4.0D);
        float damage = (float) MadokaMath.finalDamage(caster, base);
        var damageSource = MadokaDamage.magicBurst(caster);
        for (LivingEntity target : waveTargets(caster, radius, vertical)) {
            target.hurt(damageSource, damage);
        }
        consumeCheer(caster, state);
        boolean witch = data.isWitchPath();
        boolean half = !witch && data.isHalfWitch();
        spawnScaled(level, witch ? Idol.WITCH_FINALE : half ? Idol.HALF_FINALE : Idol.FINALE,
                caster.position().add(0.0D, 0.06D, 0.0D), radius / 4.6D);
        scatter(level, witch ? Idol.WITCH_PETAL : half ? Idol.HALF_PETAL : Idol.PETAL,
                caster.position().add(0.0D, 1.1D, 0.0D), 22, 0.48D, 0.10D);
        scatter(level, witch ? Idol.WITCH_APPLAUSE : half ? Idol.HALF_APPLAUSE : Idol.APPLAUSE,
                caster.position().add(0.0D, 1.2D, 0.0D), 12, 0.34D, 0.08D);
        MadokaNetwork.IdolFx.sendFinale(caster);
        play(level, caster, SoundEvents.BEACON_ACTIVATE, 0.9F, 1.1F);
        play(level, caster, SoundEvents.BELL_BLOCK, 0.75F, 1.5F);
        return SpellCasting.RESULT_SUCCESS;
    }

    /** 偶像麦克风音符弹可命中的目标。 */
    public static boolean isNoteTarget(ServerPlayer caster, LivingEntity target) {
        return (Faction.isFamiliar(target) || isPracticeTarget(target)) && SpellCasting.canAffect(caster, target);
    }

    /** 偶像麦克风音符：直接命中 60% 攻击力，落点音波 35% 攻击力，命中至少一名敌人回复 1 点喝彩。 */
    public static boolean noteImpact(ServerLevel level, ServerPlayer caster, Vec3 point, LivingEntity direct) {
        double attack = caster.getAttributeValue(Attributes.ATTACK_DAMAGE);
        float directDamage = (float) MadokaMath.finalDamage(caster, attack * 0.6D);
        float burstDamage = (float) MadokaMath.finalDamage(caster, attack * 0.35D);
        var source = MadokaDamage.magicBurst(caster);
        boolean hit = false;
        if (direct != null && direct.isAlive() && isNoteTarget(caster, direct)
                && direct.hurt(source, directDamage)) {
            hit = true;
        }
        double radius = 3.0D;
        AABB box = new AABB(point.x - radius, point.y - 2.0D, point.z - radius,
                point.x + radius, point.y + 2.0D, point.z + radius);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box,
                e -> isNoteTarget(caster, e))) {
            if (target == direct) {
                continue;
            }
            Vec3 offset = target.position().add(0.0D, target.getBbHeight() * 0.5D, 0.0D).subtract(point);
            if (offset.x * offset.x + offset.z * offset.z <= radius * radius
                    && Math.abs(offset.y) <= 2.0D + target.getBbHeight() * 0.5D
                    && target.hurt(source, burstDamage)) {
                hit = true;
            }
        }
        if (hit) {
            addCheer(caster, 1);
        }
        return hit;
    }

    private static List<LivingEntity> waveTargets(ServerPlayer caster, double radius, double vertical) {
        ServerLevel level = caster.serverLevel();
        AABB box = caster.getBoundingBox().inflate(radius, vertical, radius);
        List<LivingEntity> targets = new ArrayList<>();
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box,
                e -> Faction.isFamiliar(e) || isPracticeTarget(e))) {
            if (!SpellCasting.canAffect(caster, target)) {
                continue;
            }
            double dx = target.getX() - caster.getX();
            double dz = target.getZ() - caster.getZ();
            double dy = target.getY() - caster.getY();
            double reach = vertical + target.getBbHeight();
            if (dx * dx + dz * dz <= radius * radius && dy >= -reach && dy <= reach) {
                targets.add(target);
            }
        }
        return targets;
    }

    private static boolean isPracticeTarget(LivingEntity entity) {
        var id = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        return id != null && ("dummmmmmy".equals(id.getNamespace())
                || "minecraft".equals(id.getNamespace()) && "armor_stand".equals(id.getPath()));
    }

    private static void addCheer(ServerPlayer player, int amount) {
        if (amount <= 0) {
            return;
        }
        IdolState state = STATES.computeIfAbsent(player.getUUID(), key -> new IdolState());
        int max = maxCheer();
        int before = state.cheer;
        state.cheer = Math.min(max, before + amount);
        if (state.cheer > before) {
            MadokaNetwork.IdolCheer.send(player, state.cheer, max, state.cheer - before);
        }
    }

    private static void consumeCheer(ServerPlayer player, IdolState state) {
        int spent = state.cheer;
        if (spent <= 0) {
            return;
        }
        state.cheer = 0;
        MadokaNetwork.IdolCheer.send(player, 0, maxCheer(), -spent);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            STATES.remove(player.getUUID());
        }
    }

    private static double positive(double value, double fallback) {
        return value > 0.0D ? value : fallback;
    }

    private static long ticks(SpellDefinition definition, String key, double fallback) {
        double value = definition.parameter(key);
        return Math.round(value > 0.0D ? value : fallback);
    }

    private static void play(ServerLevel level, ServerPlayer player, SoundEvent sound, float volume, float pitch) {
        level.playSound(null, player.blockPosition(), sound, SoundSource.PLAYERS, volume, pitch);
    }

    private static void ringNotes(ServerLevel level, Vec3 center, double radius, int count) {
        double offset = level.random.nextDouble() * Math.PI * 2.0D;
        for (int i = 0; i < count; i++) {
            double angle = offset + Math.PI * 2.0D * i / count;
            double x = center.x + Math.cos(angle) * radius;
            double z = center.z + Math.sin(angle) * radius;
            double y = center.y + 0.75D + level.random.nextDouble() * 0.45D;
            level.sendParticles(ParticleTypes.NOTE, x, y, z, 0, level.random.nextDouble(), 0.0D, 0.0D, 1.0D);
        }
    }

    private static void spawnScaled(ServerLevel level, Idol particle, Vec3 position, double scale) {
        level.sendParticles(particle.get(), position.x, position.y, position.z, 0,
                scale, 0.0D, 0.0D, 1.0D);
    }

    private static void scatter(ServerLevel level, Idol particle, Vec3 center, int count, double speed, double lift) {
        double offset = level.random.nextDouble() * Math.PI * 2.0D;
        for (int i = 0; i < count; i++) {
            double a = offset + Math.PI * 2.0D * i / count;
            double v = speed * (0.7D + level.random.nextDouble() * 0.6D);
            Vec3 radial = new Vec3(Math.cos(a), 0.0D, Math.sin(a));
            Vec3 point = center.add(radial.scale(0.16D + level.random.nextDouble() * 0.2D));
            Vec3 velocity = radial.scale(v).add(0.0D, lift + level.random.nextDouble() * 0.035D, 0.0D);
            level.sendParticles(particle.get(), point.x, point.y, point.z, 0, velocity.x, velocity.y, velocity.z, 1.0D);
        }
    }
}
