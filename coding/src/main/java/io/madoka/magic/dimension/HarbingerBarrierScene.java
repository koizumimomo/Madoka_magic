package io.madoka.magic.dimension;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** 预兆的魔女：岗哨、折返隔墙和封锁试机场。所有坐标均相对于遭遇锚点。 */
public final class HarbingerBarrierScene {
    public static final String THEME = "the_harbinger";

    private static final int FLOOR = 3;
    private static final int FEET = FLOOR + 1;
    private static final int ENTRY_Z = -43;
    private static final int NORTH_WALL = -48;
    private static final int GATE_Z = -19;
    private static final int BACK_WALL = 24;
    private static final int SIDE_WALL = 23;
    private static final int HALL_ROOF = FEET + 17;
    private static final int ENTRY_ROOF = FEET + 8;

    private static final Block WALL = Blocks.DEEPSLATE_BRICKS;
    private static final Block TRIM = Blocks.POLISHED_DEEPSLATE;
    private static final Block TILES = Blocks.DEEPSLATE_TILES;
    private static final Block MARKER = Blocks.CHISELED_DEEPSLATE;
    private static final Block STRIPE = Blocks.YELLOW_TERRACOTTA;
    private static final Block LAMP = Blocks.OCHRE_FROGLIGHT;
    private static final BlockState GRATE = Blocks.IRON_BARS.defaultBlockState()
            .setValue(IronBarsBlock.EAST, true).setValue(IronBarsBlock.WEST, true);

    private HarbingerBarrierScene() {}

    public static BlockPos playerPoint(BlockPos anchor) {
        return anchor.offset(0, FEET, ENTRY_Z);
    }

    public static BlockPos bossPoint(BlockPos anchor) {
        return anchor.offset(0, FEET, 12);
    }

    public static BlockPos exitPoint(BlockPos anchor) {
        return anchor.above(FEET);
    }

    public static BlockPos guardPoint(BlockPos anchor, String entityPath) {
        return switch (entityPath) {
            case "the_watcher" -> anchor.offset(-8, FEET, -34);
            case "the_prowler" -> anchor.offset(6, FEET, -32);
            default -> null;
        };
    }

    public static boolean isBuilt(ServerLevel level, BlockPos anchor) {
        return level.getBlockState(playerPoint(anchor).below()).is(MARKER);
    }

    static boolean isInsideArena(BlockPos anchor, Vec3 player) {
        double x = player.x - anchor.getX();
        double y = player.y - anchor.getY();
        double z = player.z - anchor.getZ();
        return x >= -SIDE_WALL + 1 && x < SIDE_WALL
                && z >= GATE_Z + 1 && z < BACK_WALL
                && y >= FEET - 0.25D && y < HALL_ROOF;
    }

    static void apply(ServerLevel level, BlockPos anchor) {
        if (isBuilt(level, anchor)) {
            return;
        }
        Scene s = new Scene(level, anchor, factoryBlock("dungeon_block", Blocks.CRACKED_DEEPSLATE_BRICKS),
                factoryBlock("stone_pillar", Blocks.POLISHED_BASALT));
        buildCheckpoint(s);
        buildHall(s);
        s.set(0, FLOOR, ENTRY_Z, MARKER);
    }

    private static Block factoryBlock(String id, Block fallback) {
        return BuiltInRegistries.BLOCK.getOptional(ResourceLocation.fromNamespaceAndPath("cataclysm", id))
                .orElse(fallback);
    }

    private static void buildCheckpoint(Scene s) {
        int edge = 14;
        s.floor(edge, NORTH_WALL, GATE_Z - 1);
        s.box(-edge, edge, ENTRY_ROOF, ENTRY_ROOF, NORTH_WALL, GATE_Z - 1, s.casing);
        s.box(-edge, edge, FEET, ENTRY_ROOF - 1, NORTH_WALL, NORTH_WALL, WALL);
        for (int side : new int[]{-1, 1}) {
            int x = side * edge;
            s.box(x, x, FEET, ENTRY_ROOF - 1, NORTH_WALL + 1, GATE_Z - 1, WALL);
            for (int z : new int[]{-44, -36, -29, -22}) {
                s.box(x, x, FEET, ENTRY_ROOF - 1, z, z, s.pillar);
                s.set(side * 7, ENTRY_ROOF, z, LAMP);
            }
            // 出生位前的两段检查台挡住视线；中央走道保持敞开。
            int desk = side * 5;
            s.box(desk - 2, desk + 2, FEET, FEET + 1, -40, -39, s.casing);
            s.set(desk, FEET + 2, -39, Blocks.POLISHED_BLACKSTONE_PRESSURE_PLATE);
        }

        // 贴右绕过第一道隔墙，再向左折入主厅。没有强制清怪锁或可卡住的机关。
        s.box(-13, 6, FEET, ENTRY_ROOF - 1, -26, -26, s.casing);
        s.box(12, 13, FEET, ENTRY_ROOF - 1, -26, -26, s.casing);
        s.box(7, 11, FEET + 4, ENTRY_ROOF - 1, -26, -26, s.casing);
        s.box(-8, 2, FEET + 2, FEET + 3, -26, -26, GRATE);
        s.box(-8, 2, FEET + 2, FEET + 3, -25, -25, Blocks.GRAY_STAINED_GLASS);
        for (int x = 7; x <= 11; x++) {
            s.set(x, FLOOR, -26, x % 2 == 0 ? TILES : STRIPE);
        }
        s.box(6, 9, FLOOR, FLOOR, -29, -29, STRIPE);
        s.box(0, 9, FLOOR, FLOOR, -22, -22, STRIPE);
    }

    private static void buildHall(Scene s) {
        s.floor(SIDE_WALL, GATE_Z, BACK_WALL);
        s.box(-SIDE_WALL, SIDE_WALL, HALL_ROOF, HALL_ROOF, GATE_Z, BACK_WALL, s.casing);
        s.box(-SIDE_WALL, SIDE_WALL, FEET, HALL_ROOF - 1, BACK_WALL, BACK_WALL, WALL);
        s.box(-SIDE_WALL, -7, FEET, FEET + 5, GATE_Z, GATE_Z, WALL);
        s.box(7, SIDE_WALL, FEET, FEET + 5, GATE_Z, GATE_Z, WALL);
        s.box(-SIDE_WALL, SIDE_WALL, FEET + 6, HALL_ROOF - 1, GATE_Z, GATE_Z, s.casing);
        for (int x = -6; x <= 6; x++) {
            s.set(x, FLOOR, GATE_Z, x % 2 == 0 ? STRIPE : TILES);
        }
        s.box(-6, 6, FEET + 6, FEET + 6, GATE_Z, GATE_Z, TRIM);
        s.set(-6, FEET + 5, GATE_Z, LAMP);
        s.set(6, FEET + 5, GATE_Z, LAMP);
        for (int side : new int[]{-1, 1}) {
            int wall = side * SIDE_WALL;
            s.box(wall, wall, FEET, HALL_ROOF - 1, GATE_Z + 1, BACK_WALL - 1, WALL);
            buildServiceLane(s, side);
        }
        for (int z : new int[]{-12, -3, 6, 15}) {
            s.box(-SIDE_WALL, SIDE_WALL, HALL_ROOF - 1, HALL_ROOF - 1, z, z, TRIM);
            for (int x : new int[]{-18, -8, 8, 18}) {
                s.set(x, HALL_ROOF - 2, z, LAMP);
            }
        }
        // 三面齐平标线勾出先驱者的试机位；几何中心给战后出口，二者都不放障碍。
        s.box(-5, 5, FLOOR, FLOOR, 16, 16, TRIM);
        for (int side : new int[]{-1, 1}) {
            s.box(side * 5, side * 5, FLOOR, FLOOR, 9, 15, TRIM);
            s.set(side * 5, FLOOR, 9, LAMP);
            s.set(side * 5, FLOOR, 16, LAMP);
        }
        s.box(-2, 2, FLOOR, FLOOR, 0, 0, s.casing);
        s.set(-2, FLOOR, 0, LAMP);
        s.set(2, FLOOR, 0, LAMP);
        for (int x = -8; x <= 8; x += 4) {
            s.box(x, x, FEET + 3, FEET + 11, BACK_WALL, BACK_WALL, s.pillar);
            s.box(x, x, FEET + 6, FEET + 8, BACK_WALL, BACK_WALL, LAMP);
        }
    }

    private static void buildServiceLane(Scene s, int side) {
        int inner = side * 14;
        int outer = side * 16;
        int min = Math.min(inner, outer);
        int max = Math.max(inner, outer);
        int wall = side * SIDE_WALL;
        for (int z = GATE_Z + 2; z < BACK_WALL; z++) {
            s.set(side * 19, FLOOR, z, TRIM);
            if (Math.floorMod(z, 5) == 0) {
                s.set(side * 19, FLOOR, z, LAMP);
            }
        }
        for (int z : new int[]{-12, -3, 6, 15}) {
            // 每处都是实心掩体；后面有连续六格宽检修道，相邻掩体之间留五格横穿口。
            s.box(min, max, FEET, FEET + 4, z, z + 3, s.casing);
            s.box(inner, inner, FEET, HALL_ROOF - 2, z, z, s.pillar);
            s.set(outer, FEET + 3, z + 1, LAMP);
            s.box(wall, wall, FEET + 2, FEET + 4, z, z + 3, s.casing);
        }
    }

    private record Scene(ServerLevel level, BlockPos anchor, Block casing, Block pillar) {
        void set(int x, int y, int z, Block block) {
            set(x, y, z, block.defaultBlockState());
        }

        void set(int x, int y, int z, BlockState state) {
            level.setBlock(anchor.offset(x, y, z), state, Block.UPDATE_CLIENTS);
        }

        void box(int minX, int maxX, int minY, int maxY, int minZ, int maxZ, Block block) {
            box(minX, maxX, minY, maxY, minZ, maxZ, block.defaultBlockState());
        }

        void box(int minX, int maxX, int minY, int maxY, int minZ, int maxZ, BlockState state) {
            for (int z = minZ; z <= maxZ; z++) {
                for (int x = minX; x <= maxX; x++) {
                    for (int y = minY; y <= maxY; y++) {
                        set(x, y, z, state);
                    }
                }
            }
        }

        void floor(int edge, int minZ, int maxZ) {
            for (int z = minZ; z <= maxZ; z++) {
                for (int x = -edge; x <= edge; x++) {
                    int tone = Math.floorMod((x * 13) ^ (z * 19), 29);
                    set(x, FLOOR, z, tone == 0 ? Blocks.CRACKED_DEEPSLATE_TILES : tone < 4 ? WALL : TILES);
                }
            }
        }
    }
}
