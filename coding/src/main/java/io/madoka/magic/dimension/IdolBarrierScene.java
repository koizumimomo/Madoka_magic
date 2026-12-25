package io.madoka.magic.dimension;

import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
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
 * 检票廊与延伸台抬高一层。首领战斗逻辑与模型尚未实装，本类只负责建场景。</p>
 */
final class IdolBarrierScene {
    static final String THEME = "idol";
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

    /** 中央四芒星圆台顶面（局部 y=3 的海晶灯上方）。 */
    static BlockPos center(BlockPos a) {
        return a.offset(0, FLOOR_SHIFT + 4, 0);
    }

    /** 南侧检票廊末端。 */
    static BlockPos entry(BlockPos a) {
        return a.offset(0, FLOOR_SHIFT + 2, 34);
    }

    static boolean built(ServerLevel level, BlockPos a) {
        return level.getBlockState(entry(a).below()).is(Blocks.DEEPSLATE_TILES);
    }

    /** 首领战斗实装后供踏入内场判定；目前尚未接入。 */
    static BlockPos trigger(BlockPos a, Vec3 player) {
        double x = player.x - a.getX() - 0.5D, z = player.z - a.getZ() - 0.5D;
        double y = player.y - a.getY();
        return x * x + z * z <= 21.0D * 21.0D && y >= FLOOR_SHIFT + 0.8D && y < FLOOR_SHIFT + 16.0D
                ? center(a) : null;
    }

    static void build(ServerLevel level, BlockPos a) {
        if (built(level, a)) {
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
