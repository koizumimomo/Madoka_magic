package io.madoka.magic.dimension;

import io.madoka.magic.block.MermaidStageBlock;
import io.madoka.magic.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;

/** 封闭演奏厅：圆形拼花舞台、齐平的战斗区、五排环形座席与青铜肋拱穹顶。 */
final class MermaidBarrierScene {
    private static final int STAGE_FLOOR_OFFSET = 3;
    private static final int STAGE_RADIUS = MermaidStageBlock.HALF_WIDTH;
    // 车轮最大半宽为 24 格；含四角在内都落在不抬高、不设障碍的战斗区。
    private static final int FLAT_RADIUS = 35;
    private static final int LAST_ROW = FLAT_RADIUS + 15;
    private static final int HALL_RADIUS = LAST_ROW + 2;
    private static final int EAVE = 17;
    private static final BlockState MARKER = Blocks.WAXED_OXIDIZED_COPPER.defaultBlockState();
    private static final BlockState FLOOR = Blocks.POLISHED_DEEPSLATE.defaultBlockState();
    private static final BlockState TRIM = Blocks.DARK_PRISMARINE.defaultBlockState();
    private static final BlockState AISLE = Blocks.CYAN_TERRACOTTA.defaultBlockState();
    private static final BlockState WALL = Blocks.DEEPSLATE_BRICKS.defaultBlockState();
    private static final BlockState ROOF = Blocks.DEEPSLATE_TILES.defaultBlockState();
    private static final BlockState RIB = Blocks.WAXED_WEATHERED_CUT_COPPER.defaultBlockState();
    private static final BlockState LIGHT = Blocks.SEA_LANTERN.defaultBlockState();
    private static final BlockState FILL_LIGHT = Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 14);

    private MermaidBarrierScene() {}

    private static BlockPos stageFloor(ServerLevel level, BlockPos anchor) {
        return anchor.atY(level.getMinBuildHeight() + STAGE_FLOOR_OFFSET);
    }

    static boolean isBuilt(ServerLevel level, BlockPos anchor) {
        return level.getBlockState(stageFloor(level, anchor).below()).is(MARKER.getBlock());
    }

    static BlockPos stagePoint(ServerLevel level, BlockPos anchor) {
        return stageFloor(level, anchor).above();
    }

    static void apply(ServerLevel level, BlockPos anchor) {
        if (isBuilt(level, anchor)) {
            return;
        }
        BlockPos center = stageFloor(level, anchor);
        MermaidStageBlock stage = ModBlocks.MERMAID_STAGE.get();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int z = -HALL_RADIUS; z <= HALL_RADIUS; z++) {
            for (int x = -HALL_RADIUS; x <= HALL_RADIUS; x++) {
                int ax = Math.abs(x);
                int az = Math.abs(z);
                int radius = Math.max(ax, az) + (2 * Math.min(ax, az) + 4) / 5;
                if (radius > HALL_RADIUS) {
                    continue;
                }
                int worldX = center.getX() + x;
                int worldZ = center.getZ() + z;
                int floorY = center.getY();
                boolean aisle = Math.min(ax, az) <= 1;
                boolean spoke = Math.min(ax, az) <= 1 || Math.abs(ax - az) <= 1;
                int roofY = floorY + EAVE + Math.min(18, (HALL_RADIUS - radius) / 2);

                if (radius <= FLAT_RADIUS) {
                    BlockState top = FLOOR;
                    if (x * x + z * z <= STAGE_RADIUS * STAGE_RADIUS) {
                        top = stage.tileAt(x, z);
                    } else if (ax <= 1 && z < 0) {
                        top = AISLE;
                    } else if (radius == FLAT_RADIUS) {
                        top = ax % 5 == 0 && az % 5 == 0 ? LIGHT : TRIM;
                    }
                    set(level, pos, worldX, floorY, worldZ, top);
                    // 隐形光源没有可见表面或碰撞，不遮预警；保持中心出生柱为空。
                    if ((x != 0 || z != 0) && x % 7 == 0 && z % 7 == 0 && radius <= FLAT_RADIUS - 3) {
                        set(level, pos, worldX, floorY + 3, worldZ, FILL_LIGHT);
                    }
                } else if (radius <= LAST_ROW) {
                    int step = radius - FLAT_RADIUS - 1;
                    int rise = step / 3 + 1;
                    int tread = step % 3;
                    for (int y = 0; y < rise; y++) {
                        set(level, pos, worldX, floorY + y, worldZ, TRIM);
                    }
                    Direction outward = ax >= az ? (x < 0 ? Direction.WEST : Direction.EAST)
                            : (z < 0 ? Direction.NORTH : Direction.SOUTH);
                    BlockState seat = tread == 0
                            ? (aisle ? Blocks.PRISMARINE_BRICK_STAIRS : Blocks.CRIMSON_STAIRS).defaultBlockState()
                                    .setValue(StairBlock.FACING, outward)
                            : aisle ? AISLE : (tread == 1 ? Blocks.CRIMSON_PLANKS.defaultBlockState() : TRIM);
                    set(level, pos, worldX, floorY + rise, worldZ, seat);
                    if (aisle && tread == 2 && ax + az == radius) {
                        set(level, pos, worldX, floorY + rise, worldZ, LIGHT);
                    }
                } else {
                    // 双层实墙从底床接到檐口。内墙交错嵌灯，外墙完全封闭。
                    int along = ax >= az ? z : x;
                    boolean pilaster = spoke || Math.floorMod(along, 9) == 0;
                    for (int y = floorY; y < roofY; y++) {
                        BlockState panel = pilaster ? RIB : (y == floorY + 7 || y == floorY + 13 ? TRIM : WALL);
                        if (radius == LAST_ROW + 1 && pilaster && (y == floorY + 9 || y == floorY + 14)) {
                            panel = LIGHT;
                        }
                        set(level, pos, worldX, y, worldZ, panel);
                    }
                }

                // 每列两层封顶，使阶梯拱在升高一格时仍有实体相接。
                BlockState underside = spoke || radius == 8 || radius == 24 || radius == 40 ? RIB : ROOF;
                if (spoke && (radius == 5 || radius == 16 || radius == 29 || radius == 44)) {
                    underside = LIGHT;
                }
                set(level, pos, worldX, roofY, worldZ, underside);
                set(level, pos, worldX, roofY + 1, worldZ, ROOF);
            }
        }
        // 不与旧露天场景标记共用；已开启的旧遭遇继续沿用其原坐标。
        level.setBlock(center.below(), MARKER, Block.UPDATE_CLIENTS);
    }

    private static void set(ServerLevel level, BlockPos.MutableBlockPos pos, int x, int y, int z, BlockState state) {
        level.setBlock(pos.set(x, y, z), state, Block.UPDATE_CLIENTS);
    }
}
