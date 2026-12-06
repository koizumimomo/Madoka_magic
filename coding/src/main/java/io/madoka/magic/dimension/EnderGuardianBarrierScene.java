package io.madoka.magic.dimension;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** 破损外墙 → 双廊守卫厅 → 虚空祭坛内殿。 */
public final class EnderGuardianBarrierScene {
    public static final String THEME = "ender_guardian";
    private static final int FLOOR_Y = 3; // 保持原结界平地高度，出口可以继续用原高度图逻辑
    private static final int FEET_Y = FLOOR_Y + 1;
    private static final int ENTRY_Z = -51;
    private static final int HALL_GATE_Z = -36;
    private static final int ARENA_GATE_Z = -21;
    private static final int ARENA_GATE_HALF_WIDTH = 4;
    private static final Block BRICK = Blocks.END_STONE_BRICKS;
    private static final Block ROUGH = Blocks.END_STONE;
    private static final Block TRIM = Blocks.PURPUR_BLOCK;
    private static final Block PILLAR = Blocks.PURPUR_PILLAR;
    private static final Block RUNE = Blocks.OBSIDIAN;
    private static final Block LIGHT = Blocks.SEA_LANTERN;
    private static final Block MARKER = Blocks.CRYING_OBSIDIAN;

    private EnderGuardianBarrierScene() {}

    public static BlockPos playerPoint(BlockPos anchor) {
        return anchor.offset(0, FEET_Y, ENTRY_Z);
    }

    public static BlockPos bossPoint(BlockPos anchor) {
        return anchor.offset(0, FEET_Y, 8);
    }

    public static BlockPos golemPoint(BlockPos anchor) {
        return anchor.offset(8, FEET_Y, -28);
    }

    public static BlockPos endermapteraPoint(BlockPos anchor, int index) {
        return index == 0 ? anchor.offset(10, FEET_Y, -45) : anchor.offset(-10, FEET_Y, -25);
    }

    public static boolean isBuilt(ServerLevel level, BlockPos anchor) {
        return level.getBlockState(playerPoint(anchor).below(2)).is(MARKER);
    }

    /** 拱门内侧与内殿地面才触发，墙头和前厅都不触发。 */
    static boolean isInsideArena(BlockPos anchor, Vec3 player) {
        double y = player.y - anchor.getY();
        if (y < FEET_Y - 0.25D || y >= FEET_Y + 6) {
            return false;
        }
        BlockPos relative = BlockPos.containing(player.x - anchor.getX(), 0, player.z - anchor.getZ());
        int x = relative.getX();
        int z = relative.getZ();
        return z > ARENA_GATE_Z && arenaInterior(x, z);
    }

    static void apply(ServerLevel level, BlockPos anchor) {
        if (isBuilt(level, anchor)) {
            return;
        }
        Scene scene = new Scene(level, anchor);
        buildCourtyard(scene);
        buildHall(scene);
        buildArena(scene);
        // 地砖下的标记只用于识别新场景，避免误把旧平地遭遇送去新落点。
        level.setBlock(playerPoint(anchor).below(2), MARKER.defaultBlockState(), Block.UPDATE_CLIENTS);
    }

    private static void buildCourtyard(Scene s) {
        s.floor(-13, 13, -55, HALL_GATE_Z);
        s.box(-13, 13, FEET_Y, FEET_Y + 4, -55, -55, BRICK);
        s.sideWalls(13, -54, HALL_GATE_Z, 4);
        // 从落点能看见左侧青灯；直线则被两段塌墙挡住。
        s.box(-5, 5, FEET_Y, FEET_Y + 3, -47, -46, BRICK);
        s.box(-2, 7, FEET_Y, FEET_Y + 2, -41, -40, BRICK);
        s.box(-5, -4, FEET_Y + 4, FEET_Y + 4, -46, -46, ROUGH);
        s.box(5, 7, FEET_Y + 3, FEET_Y + 3, -40, -40, ROUGH);
        for (int z : new int[]{-50, -47, -44, -41, -38}) {
            s.set(-8, FLOOR_Y, z, LIGHT);
        }
        s.set(-4, FLOOR_Y, -38, LIGHT);
        s.gate(HALL_GATE_Z, 13, 5);
    }

    private static void buildHall(Scene s) {
        s.floor(-13, 13, HALL_GATE_Z + 1, ARENA_GATE_Z - 1);
        s.sideWalls(13, HALL_GATE_Z + 1, ARENA_GATE_Z, 6);
        // 成对残柱形成左右两条侧廊，中央通道留宽，不用跳台、不设锁门。
        for (int side : new int[]{-1, 1}) {
            for (int z : new int[]{-33, -29, -24}) {
                int x = side * 5;
                s.box(x - 1, x + 1, FEET_Y, FEET_Y, z, z, TRIM);
                s.box(x, x, FEET_Y + 1, FEET_Y + (z == -29 ? 2 : 5), z, z, PILLAR);
                s.set(side * 3, FLOOR_Y, z, LIGHT);
                if (z != -29) {
                    s.box(Math.min(x, side * 13), Math.max(x, side * 13),
                            FEET_Y + 6, FEET_Y + 6, z, z, TRIM);
                }
            }
        }
        s.gate(ARENA_GATE_Z, 13, ARENA_GATE_HALF_WIDTH);
    }

    private static boolean arenaShape(int x, int z) {
        return Math.abs(x) <= 24 && Math.abs(z) <= 22 && Math.abs(x) + Math.abs(z) <= 36;
    }

    private static boolean arenaInterior(int x, int z) {
        return arenaShape(x, z) && arenaShape(x - 1, z) && arenaShape(x + 1, z)
                && arenaShape(x, z - 1) && arenaShape(x, z + 1);
    }

    private static void buildArena(Scene s) {
        for (int z = ARENA_GATE_Z; z <= 22; z++) {
            for (int x = -24; x <= 24; x++) {
                if (!arenaShape(x, z)) {
                    continue;
                }
                int r2 = x * x + z * z;
                s.set(x, FLOOR_Y, z, r2 >= 196 && r2 < 228 ? RUNE : paving(x, z));
                // 补齐北墙到侧墙；只给前厅拱门留口。
                if ((z == ARENA_GATE_Z && Math.abs(x) <= 13)
                        || (z > ARENA_GATE_Z && arenaInterior(x, z))) {
                    continue;
                }
                s.box(x, x, FEET_Y, FEET_Y + 7, z, z, BRICK);
                s.set(x, FEET_Y + 8, z, (x + z) % 4 == 0 ? PILLAR : TRIM);
                if ((x + z) % 7 == 0) {
                    s.set(x, FEET_Y + 3, z, LIGHT);
                }
            }
        }
        for (int side : new int[]{-1, 1}) {
            s.set(side * 14, FLOOR_Y, 0, LIGHT);
            s.set(0, FLOOR_Y, side * 14, LIGHT);
        }
        // 南墙嵌入空虚祭坛剪影；真正的灾变祭坛只用于在原世界开启传送门。
        s.box(-5, 5, FEET_Y, FEET_Y + 6, 22, 22, RUNE);
        s.box(-2, 2, FEET_Y + 2, FEET_Y + 5, 22, 22, MARKER);
        s.set(0, FEET_Y + 3, 22, LIGHT);
        s.box(-4, 4, FEET_Y + 1, FEET_Y + 1, 22, 22, PILLAR);
    }

    private static Block paving(int x, int z) {
        if (Math.abs(x) == 12 && z < ARENA_GATE_Z) {
            return TRIM;
        }
        return Math.floorMod(x * 31 ^ z * 17, 17) < 2 ? ROUGH : BRICK;
    }

    private record Scene(ServerLevel level, BlockPos anchor) {
        void set(int x, int y, int z, Block block) {
            level.setBlock(anchor.offset(x, y, z), block.defaultBlockState(), Block.UPDATE_CLIENTS);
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

        void sideWalls(int x, int minZ, int maxZ, int height) {
            for (int side : new int[]{-1, 1}) {
                box(side * x, side * x, FEET_Y, FEET_Y + height, minZ, maxZ, BRICK);
                for (int z = minZ + 2; z < maxZ; z += 5) {
                    set(side * x, FEET_Y + 2, z, LIGHT);
                    set(side * x, FEET_Y + height + 1, z, TRIM);
                }
            }
        }

        void gate(int z, int wallX, int halfWidth) {
            box(-wallX, wallX, FEET_Y + 5, FEET_Y + 7, z, z, BRICK);
            box(-wallX, -halfWidth - 1, FEET_Y, FEET_Y + 4, z, z, BRICK);
            box(halfWidth + 1, wallX, FEET_Y, FEET_Y + 4, z, z, BRICK);
            for (int side : new int[]{-1, 1}) {
                int x = side * (halfWidth + 1);
                box(x, x, FEET_Y, FEET_Y + 5, z, z, PILLAR);
                set(x, FEET_Y + 2, z, LIGHT);
            }
            set(0, FEET_Y + 6, z, MARKER);
        }
    }
}
