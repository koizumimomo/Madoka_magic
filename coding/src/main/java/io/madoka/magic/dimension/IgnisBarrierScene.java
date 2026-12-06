package io.madoka.magic.dimension;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** 燃烧的魔女：北侧前厅 → 熔沟石桥 → 守卫厅 → 火焰祭坛竞技场。 */
public final class IgnisBarrierScene {
    public static final String THEME = "ignis";
    private static final int FLOOR_Y = 3; // 与本结界原来的四层平地同高
    private static final int FEET_Y = FLOOR_Y + 1;
    private static final int ENTRY_Z = -62;
    private static final int BRIDGE_GATE_Z = -49;
    private static final int HALL_GATE_Z = -37;
    private static final int ARENA_GATE_Z = -19;
    private static final Block BRICK = Blocks.POLISHED_BLACKSTONE_BRICKS;
    private static final Block CRACKED = Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS;
    private static final Block TRIM = Blocks.POLISHED_BLACKSTONE;
    private static final Block CHISELED = Blocks.CHISELED_POLISHED_BLACKSTONE;
    private static final Block RED = Blocks.RED_NETHER_BRICKS;
    private static final Block LIGHT = Blocks.SHROOMLIGHT;
    private static final Block MARKER = Blocks.GILDED_BLACKSTONE;

    private IgnisBarrierScene() {}

    public static BlockPos playerPoint(BlockPos anchor) {
        return anchor.offset(0, FEET_Y, ENTRY_Z);
    }

    public static BlockPos bossPoint(BlockPos anchor) {
        return anchor.offset(0, FEET_Y, 7);
    }

    public static BlockPos guardPoint(BlockPos anchor, boolean revenant) {
        return revenant ? anchor.offset(4, FEET_Y, -33) : anchor.offset(-5, FEET_Y, -24);
    }

    public static boolean isBuilt(ServerLevel level, BlockPos anchor) {
        return level.getBlockState(playerPoint(anchor).below()).is(MARKER);
    }

    /** 判定玩家已越过最后一道拱门；屋顶、围墙顶和门槛外都不算。 */
    public static boolean isInsideArena(BlockPos anchor, Vec3 player) {
        double y = player.y - anchor.getY();
        if (y < FEET_Y - 0.25D || y >= FEET_Y + 6) {
            return false;
        }
        BlockPos relative = BlockPos.containing(player.x - anchor.getX(), 0, player.z - anchor.getZ());
        return relative.getZ() > ARENA_GATE_Z && arenaInterior(relative.getX(), relative.getZ());
    }

    static void apply(ServerLevel level, BlockPos anchor) {
        if (isBuilt(level, anchor)) {
            return;
        }
        Scene scene = new Scene(level, anchor);
        buildVestibule(scene);
        buildBridge(scene);
        buildHall(scene);
        buildArena(scene);
        // 最后才放标记；同时给玩家落点一块可见的地砖。
        scene.set(0, FLOOR_Y, ENTRY_Z, MARKER);
    }

    private static void buildVestibule(Scene s) {
        s.floor(-8, 13, -66, BRIDGE_GATE_Z);
        s.box(-8, 13, FEET_Y, FEET_Y + 4, -66, -66, BRICK);
        s.box(-8, -8, FEET_Y, FEET_Y + 4, -65, BRIDGE_GATE_Z, BRICK);
        s.box(13, 13, FEET_Y, FEET_Y + 4, -65, BRIDGE_GATE_Z, BRICK);
        // 横墙挡住直视路线；从右侧绕行，沿嵌入地面的火光到石桥。
        for (int x = -7; x <= 4; x++) {
            int top = FEET_Y + 3 + (Math.abs(x) % 3 == 0 ? 1 : 0);
            s.box(x, x, FEET_Y, top, -56, -55, x % 3 == 0 ? CRACKED : BRICK);
        }
        s.box(-5, -4, FEET_Y, FEET_Y, -59, -58, CRACKED);
        s.box(10, 11, FEET_Y, FEET_Y + 1, -60, -59, Blocks.BASALT);
        for (int z = -60; z <= -51; z += 3) {
            s.set(7, FLOOR_Y, z, LIGHT);
        }
        s.set(4, FLOOR_Y, -51, LIGHT);
        s.floor(-13, -9, BRIDGE_GATE_Z, BRIDGE_GATE_Z);
        s.gate(BRIDGE_GATE_Z, -13, 13, 3);
    }

    private static void buildBridge(Scene s) {
        s.floor(-13, 13, BRIDGE_GATE_Z + 1, HALL_GATE_Z - 1);
        // 先铺槽底和围沿，再开口放熔岩。两侧岩浆都低于路面一格。
        s.box(-12, 12, FLOOR_Y - 1, FLOOR_Y - 1, -48, -38, Blocks.BLACKSTONE);
        for (int side : new int[]{-1, 1}) {
            for (int x = 5; x <= 11; x++) {
                for (int z = -47; z <= -39; z++) {
                    s.set(side * x, FLOOR_Y, z, Blocks.AIR);
                    s.set(side * x, FLOOR_Y - 1, z, Blocks.LAVA);
                }
            }
            s.box(side * 13, side * 13, FEET_Y, FEET_Y + 4, -49, -37, BRICK);
            s.box(side * 4, side * 4, FEET_Y, FEET_Y, -47, -39, BRICK);
            s.set(side * 4, FEET_Y + 1, -43, Blocks.LANTERN);
        }
        s.gate(HALL_GATE_Z, -13, 13, 3);
    }

    private static void buildHall(Scene s) {
        s.floor(-13, 13, HALL_GATE_Z, ARENA_GATE_Z);
        for (int side : new int[]{-1, 1}) {
            s.box(side * 13, side * 13, FEET_Y, FEET_Y + 4, -36, ARENA_GATE_Z, BRICK);
            for (int z : new int[]{-34, -27, -22}) {
                int x = side * 9;
                s.box(x - 1, x + 1, FEET_Y, FEET_Y, z - 1, z + 1, TRIM);
                s.box(x, x, FEET_Y + 1, FEET_Y + 2 + Math.abs(z % 3), z, z, Blocks.POLISHED_BASALT);
                s.set(side * 7, FLOOR_Y, z, LIGHT);
            }
        }
        // 中间与两侧始终畅通；拱门不受守卫生死影响。
        for (int z = -35; z < ARENA_GATE_Z; z += 4) {
            s.set(0, FLOOR_Y, z, CHISELED);
        }
    }

    private static boolean arenaShape(int x, int z) {
        return Math.abs(x) <= 23 && Math.abs(z - 2) <= 21 && Math.abs(x) + Math.abs(z - 2) <= 36;
    }

    private static boolean arenaInterior(int x, int z) {
        return arenaShape(x, z) && arenaShape(x - 1, z) && arenaShape(x + 1, z)
                && arenaShape(x, z - 1) && arenaShape(x, z + 1);
    }

    private static void buildArena(Scene s) {
        for (int z = ARENA_GATE_Z; z <= 23; z++) {
            for (int x = -23; x <= 23; x++) {
                if (!arenaShape(x, z)) {
                    continue;
                }
                int ring = x * x + z * z;
                s.set(x, FLOOR_Y, z, ring >= 121 && ring < 145 ? RED : paving(x, z));
                if (arenaInterior(x, z) || (z == ARENA_GATE_Z && Math.abs(x) <= 15)) {
                    continue;
                }
                s.box(x, x, FEET_Y, FEET_Y + 5, z, z, BRICK);
                s.set(x, FEET_Y + 6, z, (x + z) % 4 == 0 ? CHISELED : TRIM);
                if ((x + z) % 7 == 0) {
                    s.set(x, FEET_Y + 2, z, LIGHT);
                }
            }
        }
        s.gate(ARENA_GATE_Z, -15, 15, 3);
        for (int side : new int[]{-1, 1}) {
            s.set(side * 12, FLOOR_Y, 0, LIGHT);
            s.set(0, FLOOR_Y, side * 12, LIGHT);
        }
        // 用原版方块砌一座装饰性祭坛，嵌在南墙内，不引入灾变祭坛的右键功能。
        s.box(-6, 6, FEET_Y, FEET_Y + 4, 23, 23, RED);
        s.box(-4, 4, FEET_Y, FEET_Y, 22, 23, CHISELED);
        s.box(-2, 2, FEET_Y + 1, FEET_Y + 3, 23, 23, LIGHT);
        s.box(-6, 6, FEET_Y + 5, FEET_Y + 5, 23, 23, CHISELED);
        for (int x : new int[]{-5, 5}) {
            s.box(x, x, FEET_Y, FEET_Y + 4, 22, 22, Blocks.POLISHED_BASALT);
        }
    }

    private static Block paving(int x, int z) {
        return Math.floorMod(x * 31 ^ z * 17, 11) < 2 ? CRACKED : BRICK;
    }

    private record Scene(ServerLevel level, BlockPos anchor) {
        void set(int x, int y, int z, Block block) {
            BlockState state = block.defaultBlockState();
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
                    set(x, FLOOR_Y, z, paving(x, z));
                }
            }
        }

        void gate(int z, int minX, int maxX, int halfWidth) {
            box(minX, maxX, FEET_Y + 5, FEET_Y + 6, z, z, BRICK);
            box(minX, -halfWidth - 1, FEET_Y, FEET_Y + 4, z, z, BRICK);
            box(halfWidth + 1, maxX, FEET_Y, FEET_Y + 4, z, z, BRICK);
            for (int x : new int[]{-halfWidth - 1, halfWidth + 1}) {
                box(x, x, FEET_Y, FEET_Y + 4, z, z, TRIM);
                set(x, FEET_Y + 2, z, LIGHT);
                set(x, FEET_Y + 5, z, CHISELED);
            }
            for (int x : new int[]{-halfWidth, halfWidth}) {
                set(x, FEET_Y + 4, z, RED);
            }
        }
    }
}
