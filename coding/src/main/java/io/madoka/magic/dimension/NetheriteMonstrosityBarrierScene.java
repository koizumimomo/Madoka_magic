package io.madoka.magic.dimension;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.phys.Vec3;

/** 锻造魔女：卸料站 → 废弃铸造线 → 沉炉工坊。锚点仍是击败首领后的出口中心。 */
public final class NetheriteMonstrosityBarrierScene {
    public static final String THEME = "netherite_monstrosity";

    private static final int FLOOR_Y = 3;
    private static final int FEET_Y = FLOOR_Y + 1;
    private static final int ENTRY_Z = -56;
    private static final int GATE_Z = -18;
    private static final int GATE_HALF_WIDTH = 5;
    private static final int ARENA_HALF_WIDTH = 25;
    private static final int BACK_WALL_Z = 24;

    private static final Block DECK = Blocks.DEEPSLATE_TILES;
    private static final Block WALL = Blocks.DEEPSLATE_BRICKS;
    private static final Block FRAME = Blocks.POLISHED_BASALT;
    private static final Block IRON = Blocks.IRON_BLOCK;
    private static final Block COPPER = Blocks.WAXED_CUT_COPPER;
    private static final Block OLD_COPPER = Blocks.WAXED_WEATHERED_CUT_COPPER;
    private static final Block HEAT = Blocks.SHROOMLIGHT;
    private static final Block MARKER = Blocks.CHISELED_DEEPSLATE;
    private static final BlockState RAIL = Blocks.RAIL.defaultBlockState()
            .setValue(RailBlock.SHAPE, RailShape.NORTH_SOUTH);
    private static final BlockState GRATING = Blocks.IRON_BARS.defaultBlockState()
            .setValue(IronBarsBlock.NORTH, true).setValue(IronBarsBlock.SOUTH, true);
    private static final BlockState HANGING_LAMP = Blocks.SOUL_LANTERN.defaultBlockState()
            .setValue(LanternBlock.HANGING, true);

    private NetheriteMonstrosityBarrierScene() {}

    public static BlockPos playerPoint(BlockPos anchor) {
        return anchor.offset(0, FEET_Y, ENTRY_Z);
    }

    public static BlockPos bossPoint(BlockPos anchor) {
        return anchor.offset(0, FEET_Y, 17);
    }

    public static boolean isBuilt(ServerLevel level, BlockPos anchor) {
        return level.getBlockState(playerPoint(anchor).below()).is(MARKER);
    }

    /** 只在炉厅内有效：门槛前未进场，高梁和外围墙顶也不算。 */
    public static boolean isInsideArena(BlockPos anchor, Vec3 player) {
        double x = player.x - anchor.getX();
        double y = player.y - anchor.getY();
        double z = player.z - anchor.getZ();
        return x >= -ARENA_HALF_WIDTH + 1 && x < ARENA_HALF_WIDTH
                && z >= GATE_Z + 1 && z < BACK_WALL_Z
                && y >= FEET_Y - 0.25D && y < FEET_Y + 5;
    }

    static void apply(ServerLevel level, BlockPos anchor) {
        if (isBuilt(level, anchor)) {
            return;
        }
        Scene s = new Scene(level, anchor);
        buildReceiving(s);
        buildCastingLine(s);
        buildFurnaceHall(s);
        // 放在最后，且和旧平地的黑石地面不同；旧遭遇仍可回退到原落点。
        s.set(0, FLOOR_Y, ENTRY_Z, MARKER);
    }

    private static void buildReceiving(Scene s) {
        s.floor(-12, 12, -60, -47);
        s.box(-12, 12, FEET_Y, FEET_Y + 5, -60, -60, WALL);
        for (int side : new int[]{-1, 1}) {
            int x = side * 12;
            s.box(x, x, FEET_Y, FEET_Y + 4, -59, -47, WALL);
            for (int z : new int[]{-57, -49}) {
                s.box(x, x, FEET_Y, FEET_Y + 7, z, z, FRAME);
            }
            s.box(x, x, FEET_Y + 6, FEET_Y + 6, -57, -49, FRAME);
        }
        for (int z : new int[]{-57, -49}) {
            s.box(-12, 12, FEET_Y + 7, FEET_Y + 7, z, z, FRAME);
            s.set(-4, FEET_Y + 6, z, HANGING_LAMP);
            s.set(5, FEET_Y + 6, z, HANGING_LAMP);
        }
        // 卸料台两边的冷却铸件，避开落点和整条中路。
        for (int z : new int[]{-56, -53, -50}) {
            s.box(-10, -6, FEET_Y, FEET_Y, z, z + 1, OLD_COPPER);
            s.box(8, 10, FEET_Y, FEET_Y, z, z, IRON);
            s.set(9, FEET_Y + 1, z, FRAME);
        }
    }

    private static void buildCastingLine(Scene s) {
        s.floor(-12, 12, -46, GATE_Z - 1);
        for (int z = -59; z <= -43; z++) {
            s.set(2, FEET_Y, z, RAIL);
            s.set(4, FEET_Y, z, RAIL);
            if (z % 3 == 0) {
                s.set(3, FLOOR_Y, z, FRAME);
            }
        }
        for (int side : new int[]{-1, 1}) {
            int x = side * 12;
            s.box(x, x, FEET_Y, FEET_Y + 4, -46, GATE_Z, WALL);
            for (int z : new int[]{-44, -35, -25}) {
                s.box(x, x, FEET_Y, FEET_Y + 8, z, z, FRAME);
            }
        }
        s.box(-12, 12, FEET_Y + 8, FEET_Y + 8, -44, -44, FRAME);
        s.box(5, 5, FEET_Y + 4, FEET_Y + 7, -44, -44, Blocks.CHAIN);
        s.box(5, 6, FEET_Y + 3, FEET_Y + 3, -44, -44, IRON);
        s.set(6, FEET_Y + 4, -44, IRON); // 短钩钩尖，下面仍可通行

        // 轨道终点侧翻的铁水包：敞口朝左，主通路从它左侧绕过。
        s.box(2, 8, FEET_Y, FEET_Y, -42, -36, OLD_COPPER);
        s.box(7, 8, FEET_Y + 1, FEET_Y + 4, -42, -36, COPPER);
        s.box(4, 8, FEET_Y + 3, FEET_Y + 4, -41, -37, COPPER);
        s.box(4, 6, FEET_Y + 1, FEET_Y + 3, -42, -42, OLD_COPPER);
        s.box(4, 6, FEET_Y + 1, FEET_Y + 3, -36, -36, OLD_COPPER);
        s.box(1, 3, FEET_Y, FEET_Y, -40, -38, IRON);
        s.box(2, 3, FLOOR_Y, FLOOR_Y, -37, -35, Blocks.SMOOTH_BASALT);
        s.set(1, FLOOR_Y, -37, Blocks.SMOOTH_BASALT);

        // 两座空铸模沉进台面；主路、右侧检修道均不经过铸模。
        for (int z : new int[]{-34, -27}) {
            s.box(5, 9, FEET_Y, FEET_Y, z, z + 3, FRAME);
            s.box(6, 8, FEET_Y, FEET_Y, z + 1, z + 2, Blocks.AIR);
            s.box(6, 8, FLOOR_Y, FLOOR_Y, z + 1, z + 2, OLD_COPPER);
        }
        for (int z = -46; z < GATE_Z; z += 4) {
            int x = z < -26 ? -4 : -2;
            s.set(x, FLOOR_Y, z, IRON);
            if (z % 8 == -2) {
                s.set(x - 1, FLOOR_Y, z, Blocks.SEA_LANTERN);
            }
        }
    }

    private static void buildFurnaceHall(Scene s) {
        s.floor(-ARENA_HALF_WIDTH, ARENA_HALF_WIDTH, GATE_Z, BACK_WALL_Z);
        // 入口全开，地面连续；顶梁与墙外侧比触发高度高。
        s.box(-ARENA_HALF_WIDTH, ARENA_HALF_WIDTH, FEET_Y + 7, FEET_Y + 8, GATE_Z, GATE_Z, FRAME);
        s.box(-ARENA_HALF_WIDTH, -GATE_HALF_WIDTH - 1, FEET_Y, FEET_Y + 6, GATE_Z, GATE_Z, WALL);
        s.box(GATE_HALF_WIDTH + 1, ARENA_HALF_WIDTH, FEET_Y, FEET_Y + 6, GATE_Z, GATE_Z, WALL);
        s.set(0, FEET_Y + 6, GATE_Z, HANGING_LAMP);
        s.box(-ARENA_HALF_WIDTH, ARENA_HALF_WIDTH, FEET_Y, FEET_Y + 9, BACK_WALL_Z, BACK_WALL_Z, WALL);
        for (int side : new int[]{-1, 1}) {
            int x = side * ARENA_HALF_WIDTH;
            s.box(x, x, FEET_Y, FEET_Y + 7, GATE_Z + 1, BACK_WALL_Z - 1, WALL);
            for (int z : new int[]{-12, 0, 12}) {
                s.box(x - 1, x + 1, FEET_Y, FEET_Y + 9, z, z, FRAME);
                s.set(side * 23, FEET_Y + 1, z, FRAME);
                s.set(side * 23, FEET_Y + 2, z, Blocks.SOUL_LANTERN);
            }
            buildTrough(s, side);
            // 和地板齐平的铁制定位线；锚点中央无设备，给出口留位置。
            for (int z = -13; z <= 13; z += 2) {
                s.set(side * 12, FLOOR_Y, z, FRAME);
            }
        }
        // 高架吊梁跨过炉厅，不在中央落柱。
        for (int z : new int[]{-12, 12}) {
            s.box(-ARENA_HALF_WIDTH, ARENA_HALF_WIDTH, FEET_Y + 9, FEET_Y + 9, z, z, FRAME);
            s.set(-8, FEET_Y + 8, z, HANGING_LAMP);
            s.set(8, FEET_Y + 8, z, HANGING_LAMP);
        }
        buildFurnace(s);
    }

    private static void buildTrough(Scene s, int side) {
        int minX = side < 0 ? -21 : 17;
        int maxX = side < 0 ? -17 : 21;
        // 先砌槽底和槽壁，再注入熔岩，避免成型时外溢。下沉一格，南北两端不设横栏。
        s.box(minX, maxX, FLOOR_Y - 2, FLOOR_Y - 2, -8, 8, FRAME);
        s.box(minX - 1, maxX + 1, FLOOR_Y - 1, FLOOR_Y - 1, -8, 8, FRAME);
        s.box(minX, maxX, FLOOR_Y, FLOOR_Y, -7, 7, Blocks.AIR);
        s.box(minX, maxX, FLOOR_Y - 1, FLOOR_Y - 1, -7, 7, Blocks.LAVA);
        s.box(minX - 1, maxX + 1, FLOOR_Y, FLOOR_Y, -8, -8, OLD_COPPER);
        s.box(minX - 1, maxX + 1, FLOOR_Y, FLOOR_Y, 8, 8, OLD_COPPER);
        int guardX = side * 16;
        for (int z = -7; z <= 7; z++) {
            s.set(guardX, FLOOR_Y, z, OLD_COPPER);
            s.set(guardX, FEET_Y, z, z == -7 || z == 7 ? FRAME.defaultBlockState() : GRATING);
        }
    }

    private static void buildFurnace(Scene s) {
        // 门沿两侧向外折开，门洞内 13 格宽、9 格高，首领面朝入口生成。
        s.box(-10, 10, FEET_Y + 9, FEET_Y + 11, 16, BACK_WALL_Z, WALL);
        s.box(-10, 10, FEET_Y + 9, FEET_Y + 9, 15, 15, FRAME);
        for (int side : new int[]{-1, 1}) {
            int near = side * 7;
            int far = side * 10;
            s.box(Math.min(near, far), Math.max(near, far), FEET_Y, FEET_Y + 8, 16, 23, WALL);
            s.box(near, near, FEET_Y, FEET_Y + 8, 16, 16, FRAME);
            for (int i = 0; i <= 5; i++) {
                int x = side * (7 + i);
                int z = 15 - i / 2;
                s.box(x, x, FEET_Y, FEET_Y + 5, z, z, i % 2 == 0 ? COPPER : OLD_COPPER);
                s.set(x, FEET_Y + 6, z, FRAME);
            }
            int pipe = side * 8;
            s.box(pipe - 1, pipe + 1, FEET_Y + 10, FEET_Y + 15, 21, 23, FRAME);
            s.box(pipe - 1, pipe + 1, FEET_Y + 15, FEET_Y + 15, 21, 23, OLD_COPPER);
            // 浇注线贴着炉口外沿，嵌地发光，不把炉厅中央切开。
            for (int z = 12; z <= 20; z++) {
                int x = side * 14;
                s.set(x, FLOOR_Y, z, z % 3 == 0 ? HEAT : COPPER);
            }
        }
        s.box(-5, 5, FEET_Y + 1, FEET_Y + 6, BACK_WALL_Z, BACK_WALL_Z, Blocks.SMOOTH_BASALT);
        for (int x = -4; x <= 4; x += 2) {
            s.box(x, x, FEET_Y + 1, FEET_Y + 5, BACK_WALL_Z, BACK_WALL_Z, HEAT);
        }
        s.box(-6, 6, FLOOR_Y, FLOOR_Y, 16, 16, FRAME);
    }

    private record Scene(ServerLevel level, BlockPos anchor) {
        void set(int x, int y, int z, Block block) {
            set(x, y, z, block.defaultBlockState());
        }

        void set(int x, int y, int z, BlockState state) {
            level.setBlock(anchor.offset(x, y, z), state, Block.UPDATE_CLIENTS);
        }

        void box(int minX, int maxX, int minY, int maxY, int minZ, int maxZ, Block block) {
            for (int z = minZ; z <= maxZ; z++) {
                for (int x = minX; x <= maxX; x++) {
                    for (int y = minY; y <= maxY; y++) {
                        set(x, y, z, block);
                    }
                }
            }
        }

        void floor(int minX, int maxX, int minZ, int maxZ) {
            for (int z = minZ; z <= maxZ; z++) {
                for (int x = minX; x <= maxX; x++) {
                    int tone = Math.floorMod(x * 37 ^ z * 17, 19);
                    set(x, FLOOR_Y, z, tone < 2 ? Blocks.CRACKED_DEEPSLATE_TILES : tone < 5 ? WALL : DECK);
                }
            }
        }
    }
}
