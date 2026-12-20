package io.madoka.magic.client;

import io.madoka.magic.network.MadokaNetwork;
import net.minecraft.Util;
import net.minecraftforge.fml.loading.FMLPaths;

import java.nio.file.Files;
import java.nio.file.Path;

/** 偶像“喝彩”资源的客户端缓存与变化时间。 */
public final class ClientIdolState {
    private static final Path TITLES_FILE = FMLPaths.CONFIGDIR.get().resolve("madoka_magic-idol-titles.txt");
    private static int cheer;
    private static int max = 100;
    private static long gainedAt = -10000L;
    private static long spentAt = -10000L;
    private static boolean japaneseTitles;
    private static boolean titlesLoaded;

    private ClientIdolState() {
    }

    private static void ensureTitlesLoaded() {
        if (titlesLoaded) {
            return;
        }
        titlesLoaded = true;
        try {
            if (Files.exists(TITLES_FILE)) {
                japaneseTitles = Files.readString(TITLES_FILE).trim().equals("jp");
            }
        } catch (Exception ignored) {
            // 读不到就用默认英文名。
        }
    }

    public static boolean japaneseTitles() {
        ensureTitlesLoaded();
        return japaneseTitles;
    }

    public static void toggleJapaneseTitles() {
        ensureTitlesLoaded();
        japaneseTitles = !japaneseTitles;
        try {
            Files.createDirectories(TITLES_FILE.getParent());
            Files.writeString(TITLES_FILE, japaneseTitles ? "jp" : "en");
        } catch (Exception ignored) {
            // 写不进去只影响下次启动的默认名称。
        }
    }

    public static void accept(MadokaNetwork.IdolCheer msg) {
        long now = Util.getMillis();
        if (msg.cheer() > cheer) {
            gainedAt = now;
        }
        if (msg.cheer() < cheer || msg.delta() < 0) {
            spentAt = now;
        }
        cheer = Math.max(0, msg.cheer());
        max = Math.max(1, msg.max());
    }

    public static int cheer() {
        return cheer;
    }

    public static int max() {
        return max;
    }

    public static float gainAge() {
        return (Util.getMillis() - gainedAt) / 1000.0F;
    }

    public static float spentAge() {
        return (Util.getMillis() - spentAt) / 1000.0F;
    }

    public static void reset() {
        cheer = 0;
        max = 100;
        gainedAt = -10000L;
        spentAt = -10000L;
    }
}
