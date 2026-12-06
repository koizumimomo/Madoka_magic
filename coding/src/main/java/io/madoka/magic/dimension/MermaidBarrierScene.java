package io.madoka.magic.dimension;

import io.madoka.magic.entity.WitchTypes;
import io.madoka.magic.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** 人鱼魔女的露天音乐厅。中央舞台与旧平地同高，所有看台和围墙都在战斗区外。 */
final class MermaidBarrierScene {
    private static final int STAGE_FLOOR_OFFSET = 3;
    private static final int STAGE_RADIUS = 30;
    private static final int SEAT_RADIUS = 36;
    private static final int WALL_RADIUS = 38;

    private static final BlockState TRIM = Blocks.DARK_PRISMARINE.defaultBlockState();
    private static final BlockState AISLE = Blocks.CYAN_TERRACOTTA.defaultBlockState();
    private static final BlockState SEAT = Blocks.WARPED_PLANKS.defaultBlockState();
    private static final BlockState WALL = Blocks.POLISHED_DEEPSLATE.defaultBlockState();
    private static final BlockState RIB = Blocks.PRISMARINE_BRICKS.defaultBlockState();
    private static final BlockState LIGHT = Blocks.SEA_LANTERN.defaultBlockState();
    private static final BlockState MARKER = Blocks.CHISELED_DEEPSLATE.defaultBlockState();

    private MermaidBarrierScene() {}

    static void apply(ServerLevel level, BlockPos anchor) {
        BlockPos center = anchor.atY(level.getMinBuildHeight() + STAGE_FLOOR_OFFSET);
        BlockPos marker = center.below();
        if (level.getBlockState(marker).is(MARKER.getBlock())) {
            return;
        }
        BlockState floor = ModBlocks.BARRIER_FLOORS.get(WitchTypes.MERMAID).block().get().defaultBlockState();
        for (int z = -WALL_RADIUS; z <= WALL_RADIUS; z++) {
            for (int x = -WALL_RADIUS; x <= WALL_RADIUS; x++) {
                int ax = Math.abs(x);
                int az = Math.abs(z);
                // 削掉方形的四角，保留最大档车轮技能的整个方形范围（±24 格）。
                int radius = Math.max(Math.max(ax, az), (3 * (ax + az) + 4) / 5);
                if (radius > WALL_RADIUS) {
                    continue;
                }

                BlockPos base = center.offset(x, 0, z);
                if (radius <= STAGE_RADIUS) {
                    boolean entranceAisle = ax <= 2 && z <= -16;
                    boolean insetLight = (ax == az && (ax == 8 || ax == 16))
                            || (Math.min(ax, az) == 0 && (radius == 5 || radius == 26))
                            || (entranceAisle && ax == 2 && (az == 18 || az == 24 || az == 29));
                    BlockState top = floor;
                    if (insetLight) {
                        top = LIGHT;
                    } else if (entranceAisle) {
                        top = ax == 2 ? TRIM : AISLE;
                    } else if (radius >= STAGE_RADIUS - 1 || radius == 22 || ax + az == 5) {
                        top = TRIM;
                    } else if (ax + az < 5) {
                        top = AISLE;
                    }
                    level.setBlock(base, top, Block.UPDATE_CLIENTS);
                } else if (radius <= SEAT_RADIUS) {
                    // 三圈看台各升一格；轴线上的走道用不同材质延续到最外圈。
                    int rise = (radius - STAGE_RADIUS + 1) / 2;
                    for (int y = 0; y < rise; y++) {
                        level.setBlock(base.above(y), TRIM, Block.UPDATE_CLIENTS);
                    }
                    boolean aisle = Math.min(ax, az) <= 1;
                    level.setBlock(base.above(rise), aisle ? AISLE : SEAT, Block.UPDATE_CLIENTS);
                } else {
                    // 双层深色围墙与海晶石壁柱，不加屋顶，保留原有的五线谱天空。
                    int along = ax >= az ? z : x;
                    boolean rib = Math.floorMod(along, 8) == 0;
                    for (int y = 0; y <= 8; y++) {
                        BlockState state = rib ? RIB : (y == 8 ? TRIM : WALL);
                        if (radius == SEAT_RADIUS + 1 && rib && y == 5) {
                            state = LIGHT;
                        }
                        level.setBlock(base.above(y), state, Block.UPDATE_CLIENTS);
                    }
                }
            }
        }
        // 只在全部写完后标记；同一锚点若因刷怪失败重试，不重铺音乐厅。
        level.setBlock(marker, MARKER, Block.UPDATE_CLIENTS);
    }
}
