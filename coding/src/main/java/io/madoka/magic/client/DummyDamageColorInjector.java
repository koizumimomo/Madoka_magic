package io.madoka.magic.client;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.FMLPaths;
import org.slf4j.Logger;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * 自动把「魔力冲击」的颜色条目写进训练假人（dummmmmmy）的客户端配置
 * （config/dummmmmmy-client.toml 的 [visuals.damage_type_colors] 小节）。
 * 训练假人的颜色表在 config 加载时一次性读入内存，因此要尽早写入：
 * mod 构造期写入后本局即可生效；若文件尚未生成，则在 ClientSetup 和主菜单第一帧兜底补写。
 */
public final class DummyDamageColorInjector {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String DUMMY_MODID = "dummmmmmy";
    private static final String SECTION = "[visuals.damage_type_colors]";
    private static final String ENTRY = "\"madoka_magic:magic_burst\" = \"#00FF66B0\"";
    private static boolean done;
    private static boolean tickHooked;

    private DummyDamageColorInjector() {
    }

    public static void injectEarly() {
        if (!FMLEnvironment.dist.isClient() || !ModList.get().isLoaded(DUMMY_MODID)) {
            return;
        }
        tryInject("构造期");
    }

    public static void injectAtClientSetup() {
        if (!FMLEnvironment.dist.isClient() || !ModList.get().isLoaded(DUMMY_MODID)) {
            return;
        }
        tryInject("ClientSetup");
        if (!done && !tickHooked) {
            tickHooked = true;
            MinecraftForge.EVENT_BUS.addListener(DummyDamageColorInjector::onClientTick);
        }
    }

    private static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.START || done) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.screen instanceof TitleScreen) || mc.level != null) {
            return;
        }
        tryInject("主菜单兜底");
    }

    private static void tryInject(String phase) {
        if (done) {
            return;
        }
        try {
            Path file = FMLPaths.CONFIGDIR.get().resolve("dummmmmmy-client.toml");
            if (!Files.exists(file)) {
                return;
            }
            List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
            boolean inSection = false;
            int sectionIdx = -1;
            for (int i = 0; i < lines.size(); i++) {
                String trimmed = lines.get(i).trim();
                if (trimmed.startsWith("[") && trimmed.endsWith("]")) {
                    inSection = trimmed.equals(SECTION);
                    if (inSection && sectionIdx < 0) {
                        sectionIdx = i;
                    }
                    continue;
                }
                if (inSection && trimmed.contains("madoka_magic:magic_burst")) {
                    done = true;
                    return;
                }
            }
            if (sectionIdx < 0) {
                return;
            }
            lines.add(sectionIdx + 1, "\t" + ENTRY);
            Files.write(file, lines, StandardCharsets.UTF_8);
            done = true;
            LOGGER.info("[madoka_magic] 已在 dummmmmmy-client.toml 注册魔力冲击伤害颜色 #FF66B0（{}写入）", phase);
        } catch (Exception e) {
            done = true;
            LOGGER.warn("[madoka_magic] 写入 dummmmmmy 颜色配置失败（{}）：{}", phase, e.toString());
        }
    }
}
