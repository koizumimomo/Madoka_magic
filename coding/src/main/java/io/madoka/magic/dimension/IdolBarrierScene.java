package io.madoka.magic.dimension;

import com.mojang.logging.LogUtils;
import io.madoka.magic.entity.OvationPattern;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

import java.io.IOException;
import java.io.InputStream;
import java.util.zip.InflaterInputStream;

/**
 * 偶像魔女的演唱会结界灰盒「Ovation - One Seat Full House」。
 *
 * <p>结构来自 60×20×62 的 Sponge Schematic，原点偏移 (-30, 0, -27)，入口朝南（+Z）：
 * 南侧检票廊 → 中央四芒星圆台与四条延伸台 → 环形内墙/三层观众剪影/顶棚桁架。
 * 灰盒中局部 y=0 是主场地板，与其它结界的地板一样落在锚点 y+3；局部 y=1 的
 * 检票廊与延伸台抬高一层。南闸和上台路线由本类在场景导入后补齐。</p>
 */
public final class IdolBarrierScene {
    public static final String THEME = "idol";
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int WIDTH = 60, HEIGHT = 20, LENGTH = 62;
    private static final int CENTER_X = 30, CENTER_Z = 27;
    private static final int FLOOR_SHIFT = 3;
    private static final String BLOCKS_RESOURCE = "/data/madoka_magic/barrier_scenes/idol.blocks";
    /** 调色板顺序与 idol.blocks 一致；索引 0 在文件里表示空气。 */
    private static final Block[] PALETTE = {
            null,
            Blocks.CHAIN,
            Blocks.DEEPSLATE_BRICKS,
            Blocks.DEEPSLATE_TILES,
            Blocks.GOLD_BLOCK,
            Blocks.GRAY_CONCRETE,
            Blocks.IRON_BARS,
            Blocks.IRON_BLOCK,
            Blocks.LIGHT_GRAY_CONCRETE,
            Blocks.LIGHT_GRAY_STAINED_GLASS,
            Blocks.LIGHTNING_ROD,
            Blocks.MAGENTA_CONCRETE,
            Blocks.PINK_STAINED_GLASS,
            Blocks.POLISHED_BLACKSTONE,
            Blocks.POLISHED_BLACKSTONE_BRICKS,
            Blocks.POLISHED_DEEPSLATE,
            Blocks.PURPLE_STAINED_GLASS,
            Blocks.QUARTZ_BLOCK,
            Blocks.QUARTZ_SLAB,
            Blocks.SEA_LANTERN,
            Blocks.SMOOTH_QUARTZ,
            Blocks.WHITE_CONCRETE,
            Blocks.YELLOW_CONCRETE
    };
    private static volatile byte[] cachedBlocks;

    private IdolBarrierScene() {}

    /** 圆台、内场与四桥共用一个判定平面。 */
    public static BlockPos center(BlockPos a) {
        return a.offset(0, FLOOR_SHIFT + 2, 0);
    }

    /** 南侧检票廊末端。 */
    static BlockPos entry(BlockPos a) {
        return a.offset(0, FLOOR_SHIFT + 2, 34);
    }

    static boolean built(ServerLevel level, BlockPos a) {
        return level.getBlockState(entry(a).below()).is(Blocks.DEEPSLATE_TILES);
    }

    /** 南桥就绪线在闸机内侧，检票廊内不会开战。 */
    static BlockPos trigger(BlockPos a, Vec3 player) {
        double x = player.x - a.getX() - 0.5D, z = player.z - a.getZ() - 0.5D;
        double y = player.y - a.getY();
        return x * x + z * z <= OvationPattern.EDGE * OvationPattern.EDGE && y >= FLOOR_SHIFT + 0.8D && y < FLOOR_SHIFT + 16.0D
                ? center(a) : null;
    }

    static void build(ServerLevel level, BlockPos a) {
        if (built(level, a)) {
            repairPassage(level, a);
            return;
        }
        byte[] data = blocks();
        if (data == null) {
            return;
        }
        int index = 0;
        for (int y = 0; y < HEIGHT; y++) {
            int worldY = a.getY() + FLOOR_SHIFT + y;
            for (int z = 0; z < LENGTH; z++) {
                int worldZ = a.getZ() + z - CENTER_Z;
                for (int x = 0; x < WIDTH; x++, index++) {
                    int id = data[index] & 0xFF;
                    Block block = id < PALETTE.length ? PALETTE[id] : null;
                    // 灰盒留空的底层补暗色基底，避免露出结界默认的亮色地板。
                    if (y == 0 && block == null) {
                        block = Blocks.POLISHED_BLACKSTONE;
                    }
                    if (block == null) {
                        continue;
                    }
                    level.setBlock(new BlockPos(a.getX() + x - CENTER_X, worldY, worldZ),
                            block.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                }
            }
        }
        repairPassage(level, a);
    }

    // 旧场地升级不重铺看台，也不在重进时打开交战中的闸门。
    public static void repairPassage(ServerLevel level, BlockPos a) {
        if (!level.getBlockState(a.offset(0, 4, 0)).is(Blocks.OCHRE_FROGLIGHT)) {
            rebuildFloor(level, a);
        }
        if (level.getBlockState(a.offset(0, 9, 23)).is(Blocks.GOLD_BLOCK)) return;
        for (int x = -2; x <= 2; x++) {
            for (int z = 25; z >= 19; z--) {
                Block floor = Math.abs(x) == 2 ? Blocks.SMOOTH_QUARTZ : Blocks.POLISHED_DEEPSLATE;
                put(level, a, x, 4, z, floor);
                for (int y = 5; y <= 8; y++) put(level, a, x, y, z, Blocks.AIR);
            }
            put(level, a, x, 9, 23, x == 0 ? Blocks.GOLD_BLOCK : Blocks.SEA_LANTERN);
        }
        for (int x : new int[]{-3, 3}) {
            for (int z = 21; z <= 25; z++) {
                for (int y = 4; y <= 9; y++) {
                    Block block = y == 6 && (z == 21 || z == 25) ? Blocks.SEA_LANTERN
                            : y == 5 || y == 8 ? Blocks.GOLD_BLOCK : Blocks.POLISHED_BLACKSTONE;
                    put(level, a, x, y, z, block);
                }
            }
        }
    }

    // 记录纹理压在地面内，避免半砖、灯柱和高差遮住预警或卡住近战。
    private static void rebuildFloor(ServerLevel level, BlockPos a) {
        int r = OvationPattern.RADIUS;
        for (int x = -r; x <= r; x++) {
            for (int z = -r; z <= r; z++) {
                double d = Math.hypot(x,z);
                if (d > OvationPattern.EDGE) continue;
                int along = Math.max(Math.abs(x), Math.abs(z)), across = Math.min(Math.abs(x), Math.abs(z));
                Block floor = ((int) d & 1) == 0 ? Blocks.POLISHED_BLACKSTONE : Blocks.POLISHED_BLACKSTONE_BRICKS;
                if (Math.abs(d - 6) < .35 || Math.abs(d - 12) < .35 || d >= r-.45) floor = Blocks.DEEPSLATE_TILES;
                if (across <= 2) floor = across == 2 ? Blocks.SMOOTH_QUARTZ : Blocks.POLISHED_DEEPSLATE;
                if (across == 0 && along == OvationPattern.CALLER_RADIUS) floor = Blocks.SEA_LANTERN;
                if (across == 1 && along == OvationPattern.CALLER_RADIUS) floor = Blocks.MAGENTA_CONCRETE;
                if (along == OvationPattern.ANCHOR && across == 0) floor = Blocks.GOLD_BLOCK;
                if (d < 4) floor = Blocks.POLISHED_BLACKSTONE;
                if (along + across * 2 <= 4) floor = across == 0 ? Blocks.OCHRE_FROGLIGHT : Blocks.GOLD_BLOCK;
                if (z == r && across <= 1) floor = Blocks.MAGENTA_CONCRETE;
                put(level, a, x, 4, z, floor);
                for (int y=5; y<=8; y++) {
                    if (!level.isEmptyBlock(a.offset(x,y,z))) put(level, a, x, y, z, Blocks.AIR);
                }
            }
        }
    }

    public static boolean isLamp(BlockPos a, BlockPos pos) {
        BlockPos local = pos.subtract(a);
        return Math.abs(local.getX()) == 3 && local.getY() == 6
                && (local.getZ() == 21 || local.getZ() == 25);
    }

    public static void setGate(ServerLevel level, BlockPos a, boolean closed) {
        if (closed) {
            // 队友可能还在闸下，封门前把他们送到内侧。
            for (var player : level.players()) {
                if (Math.abs(player.getZ() - a.getZ() - 23.5D) < 1 && Math.abs(player.getX() - a.getX() - 0.5D) < 3
                        && player.getY() >= a.getY() + 4 && player.getY() < a.getY() + 9) {
                    admit(player, a);
                }
            }
        }
        for (int x = -2; x <= 2; x++) {
            for (int y = 5; y <= 8; y++) {
                put(level, a, x, y, 23, closed ? Blocks.PURPLE_STAINED_GLASS : Blocks.AIR);
            }
        }
    }

    public static void admit(ServerPlayer player, BlockPos a) {
        player.teleportTo(a.getX() + 0.5D, a.getY() + 5, a.getZ() + 20.5D);
    }

    private static void put(ServerLevel level, BlockPos a, int x, int y, int z, Block block) {
        level.setBlock(a.offset(x, y, z), block.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    private static byte[] blocks() {
        byte[] data = cachedBlocks;
        if (data != null) {
            return data;
        }
        synchronized (IdolBarrierScene.class) {
            if (cachedBlocks != null) {
                return cachedBlocks;
            }
            try (InputStream raw = IdolBarrierScene.class.getResourceAsStream(BLOCKS_RESOURCE)) {
                if (raw == null) {
                    LOGGER.error("偶像魔女结界资源缺失：{}", BLOCKS_RESOURCE);
                    return null;
                }
                try (InflaterInputStream zip = new InflaterInputStream(raw)) {
                    byte[] decoded = zip.readAllBytes();
                    if (decoded.length != WIDTH * HEIGHT * LENGTH) {
                        LOGGER.error("偶像魔女结界数据长度异常：{}（应为 {}）",
                                decoded.length, WIDTH * HEIGHT * LENGTH);
                        return null;
                    }
                    cachedBlocks = decoded;
                    return decoded;
                }
            } catch (IOException e) {
                LOGGER.error("读取偶像魔女结界数据失败", e);
                return null;
            }
        }
    }
}
