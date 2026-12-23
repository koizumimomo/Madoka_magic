package io.madoka.magic.dimension;

import io.madoka.magic.dimension.RelicCourt.Mason;
import io.madoka.magic.entity.WitchTypes;
import io.madoka.magic.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * 变形的魔女 · 巨胶之胃。
 *
 * <p>北侧食道走廊通向牙齿门与半透明胃腔；胃腔是半径 28 的圆形平地，半径 10 以外的地面保持齐平。
 * 半血后 {@link #onSplit} 把胶池扩大并换暖色，对应「消化加速」。</p>
 */
public final class GluttonyBarrierScene {
    public static final String THEME = WitchTypes.GLUTTONY;
    static final double COMBAT_RADIUS = 26.0D;
    private static final int FLOOR = 3;
    private static final int ENTRY_Z = -56;
    private static final int MOUTH_Z = -30;
    private static final int CHAMBER_RADIUS = 28;
    private static final int SHELL_RADIUS = 32;
    private static final double DOME_RADIUS = 34.0D;
    private static final double WINDOW_HALF_ANGLE = 0.055D;
    private static final Block MARKER = Blocks.GREEN_GLAZED_TERRACOTTA;

    private GluttonyBarrierScene() {}

    public static boolean isBuilt(ServerLevel level, BlockPos anchor) {
        return level.getBlockState(entry(anchor).below()).is(MARKER);
    }

    static BlockPos entry(BlockPos anchor) {
        return anchor.offset(0, FLOOR + 1, ENTRY_Z);
    }

    public static BlockPos center(BlockPos anchor) {
        return anchor.offset(0, FLOOR + 1, 0);
    }

    public static boolean inside(BlockPos anchor, Vec3 pos) {
        double dx = pos.x - anchor.getX() - 0.5D;
        double dz = pos.z - anchor.getZ() - 0.5D;
        double dy = pos.y - anchor.getY();
        return dx * dx + dz * dz <= COMBAT_RADIUS * COMBAT_RADIUS
                && dy >= FLOOR + 0.5D && dy <= FLOOR + 26.0D;
    }

    static BlockPos trigger(BlockPos anchor, Vec3 player) {
        return inside(anchor, player) ? center(anchor) : null;
    }

    static void apply(ServerLevel level, BlockPos anchor) {
        if (isBuilt(level, anchor)) {
            return;
        }
        Mason m = new Mason(level, anchor);
        corridor(m);
        chamber(m);
        m.put(0, FLOOR, ENTRY_Z, MARKER);
    }

    /** 二阶段：胶池扩到半径 10 并换亮色，膜窗换成赭黄蛙明灯；只换块不改碰撞。 */
    public static void onSplit(ServerLevel level, BlockPos anchor) {
        if (!isBuilt(level, anchor)) {
            return;
        }
        Mason m = new Mason(level, anchor);
        for (int z = -10; z <= 10; z++) {
            for (int x = -10; x <= 10; x++) {
                double r = Math.hypot(x, z);
                if (r <= 6.0D) {
                    m.put(x, FLOOR, z, Blocks.YELLOW_STAINED_GLASS);
                } else if (r <= 10.0D) {
                    m.put(x, FLOOR, z, Blocks.LIME_STAINED_GLASS);
                    m.put(x, FLOOR - 1, z, Blocks.SHROOMLIGHT);
                }
            }
        }
        for (int z = -SHELL_RADIUS; z <= SHELL_RADIUS; z++) {
            for (int x = -SHELL_RADIUS; x <= SHELL_RADIUS; x++) {
                double r = Math.hypot(x, z);
                if (r <= CHAMBER_RADIUS || r > SHELL_RADIUS || windowAt(x, z) < 0) {
                    continue;
                }
                if (r > 29.6D && r <= 30.8D) {
                    for (int y = 5; y <= 9; y++) {
                        m.put(x, y, z, Blocks.OCHRE_FROGLIGHT);
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------ 食道走廊

    private static void corridor(Mason m) {
        Block floor = floor();
        for (int z = ENTRY_Z - 2; z <= MOUTH_Z; z++) {
            for (int x = -5; x <= 5; x++) {
                if (Math.abs(x) >= 4) {
                    for (int y = FLOOR; y <= FLOOR + 9; y++) {
                        m.put(x, y, z, corridorWall(z, y, x));
                    }
                } else {
                    m.put(x, FLOOR, z, floor);
                    m.put(x, FLOOR + 8, z, Blocks.PACKED_MUD);
                    m.put(x, FLOOR + 9, z, Blocks.GREEN_TERRACOTTA);
                }
            }
        }
        for (int x = -5; x <= 5; x++) {
            for (int y = FLOOR; y <= FLOOR + 9; y++) {
                m.put(x, y, ENTRY_Z - 3, corridorWall(ENTRY_Z - 3, y, x));
            }
        }
        m.put(0, 7, ENTRY_Z - 3, Blocks.MOSS_BLOCK);
        m.put(-2, 7, ENTRY_Z - 3, Blocks.LIME_STAINED_GLASS);
        m.put(2, 7, ENTRY_Z - 3, Blocks.LIME_STAINED_GLASS);
        m.put(-2, 7, ENTRY_Z - 4, Blocks.SHROOMLIGHT);
        m.put(2, 7, ENTRY_Z - 4, Blocks.SHROOMLIGHT);
        for (int z : new int[]{-54, -46, -38}) {
            for (int side = -1; side <= 1; side += 2) {
                m.put(side * 4, 6, z, Blocks.LIME_STAINED_GLASS);
                m.put(side * 5, 6, z, Blocks.SHROOMLIGHT);
            }
        }
        for (int z : new int[]{-52, -44, -36}) {
            m.put(0, FLOOR + 8, z, Blocks.SHROOMLIGHT);
        }
    }

    private static Block corridorWall(int z, int y, int x) {
        int tone = Math.floorMod(z * 3 + y * 5 + x * 2, 11);
        if (tone <= 2) {
            return Blocks.MOSS_BLOCK;
        }
        if (tone == 4) {
            return Blocks.PACKED_MUD;
        }
        return Blocks.GREEN_TERRACOTTA;
    }

    // ------------------------------------------------------------ 胃腔与穹顶

    private static void chamber(Mason m) {
        Block floor = floor();
        for (int z = -SHELL_RADIUS; z <= SHELL_RADIUS; z++) {
            for (int x = -SHELL_RADIUS; x <= SHELL_RADIUS; x++) {
                double r = Math.hypot(x, z);
                if (r > SHELL_RADIUS) {
                    continue;
                }
                int top = roofY(r);
                if (r <= CHAMBER_RADIUS) {
                    m.put(x, FLOOR, z, arenaFloor(x, z, r, floor));
                    m.put(x, top, z, ceilingBlock(x, z));
                    m.put(x, top + 1, z, ceilingBlock(x, z));
                } else {
                    for (int y = FLOOR; y <= top; y++) {
                        if (isMouth(x, z) && y > FLOOR && y <= FLOOR + 7) {
                            continue;
                        }
                        m.put(x, y, z, y == FLOOR ? floor : wallBlock(x, y, z, r));
                    }
                    if (!(isMouth(x, z) && top + 1 <= FLOOR + 7)) {
                        m.put(x, top + 1, z, ceilingBlock(x, z));
                    }
                }
            }
        }
        for (int z = -6; z <= 6; z++) {
            for (int x = -6; x <= 6; x++) {
                if (Math.hypot(x, z) <= 6.0D) {
                    m.put(x, FLOOR - 1, z, Blocks.SHROOMLIGHT);
                }
            }
        }
        for (int z = -7; z <= 7; z++) {
            for (int x = -7; x <= 7; x++) {
                double r = Math.hypot(x, z);
                if (r <= 6.0D) {
                    int top = roofY(r);
                    m.put(x, top, z, Blocks.LIME_STAINED_GLASS);
                    m.put(x, top + 1, z, Blocks.SHROOMLIGHT);
                }
            }
        }
        ribs(m);
        glands(m);
    }

    private static Block arenaFloor(int x, int z, double r, Block floor) {
        if (r <= 6.0D) {
            return Blocks.LIME_STAINED_GLASS;
        }
        if (r <= 10.0D) {
            return r <= 8.0D ? Blocks.MOSS_BLOCK : Blocks.GREEN_TERRACOTTA;
        }
        if (r >= 27.0D) {
            return Blocks.GREEN_TERRACOTTA;
        }
        if (r > 12.0D && r < 25.0D && Math.floorMod(x, 8) == 0 && Math.floorMod(z, 8) == 0
                && ((Math.floorDiv(x, 8) + Math.floorDiv(z, 8)) & 1) == 0) {
            return Blocks.OCHRE_FROGLIGHT;
        }
        double fold = Math.cos(9.0D * Math.atan2(z, x) + r * 0.18D);
        if (fold > 0.88D) {
            return Blocks.LIME_TERRACOTTA;
        }
        if (fold < -0.92D) {
            return Blocks.MOSS_BLOCK;
        }
        return floor;
    }

    private static int roofY(double r) {
        double k = Math.max(0.0D, 1.0D - (r * r) / (DOME_RADIUS * DOME_RADIUS));
        return FLOOR + (int) Math.round(18.0D * Math.sqrt(k));
    }

    private static Block wallBlock(int x, int y, int z, double r) {
        if (windowAt(x, z) >= 0 && y >= 5 && y <= 9) {
            if (r <= 29.6D) {
                return Blocks.LIME_STAINED_GLASS;
            }
            if (r <= 30.8D) {
                return Blocks.SHROOMLIGHT;
            }
        }
        double a = Math.atan2(z, x);
        if (y <= FLOOR + 2) {
            return Math.floorMod((int) Math.round(a * 6.0D), 2) == 0 ? Blocks.MOSS_BLOCK : Blocks.GREEN_TERRACOTTA;
        }
        int fold = (int) Math.floor((a + Math.PI) / (Math.PI / 10.0D));
        int tone = Math.floorMod(fold * 7 + y * 5, 9);
        if (tone <= 2) {
            return Blocks.MOSS_BLOCK;
        }
        if (tone == 3) {
            return Blocks.LIME_TERRACOTTA;
        }
        if (tone == 4) {
            return Blocks.PACKED_MUD;
        }
        return Blocks.GREEN_TERRACOTTA;
    }

    private static Block ceilingBlock(int x, int z) {
        int tone = Math.floorMod(x * 3 + z * 5 + Math.floorDiv(x, 4), 7);
        if (tone <= 1) {
            return Blocks.PACKED_MUD;
        }
        if (tone == 2) {
            return Blocks.MOSS_BLOCK;
        }
        return Blocks.GREEN_TERRACOTTA;
    }

    private static boolean isMouth(int x, int z) {
        return z >= -32 && z <= -27 && Math.abs(x) <= 3;
    }

    private static int windowAt(double x, double z) {
        double a = Math.atan2(z, x);
        for (int k = 0; k < 8; k++) {
            double c = -Math.PI / 2.0D + Math.PI / 8.0D + k * Math.PI / 4.0D;
            double d = Math.atan2(Math.sin(a - c), Math.cos(a - c));
            if (Math.abs(d) <= WINDOW_HALF_ANGLE) {
                return k;
            }
        }
        return -1;
    }

    private static void ribs(Mason m) {
        for (int k = 0; k < 6; k++) {
            double a = k * Math.PI / 3.0D;
            double dx = Math.cos(a), dz = Math.sin(a);
            for (int s = -30; s <= 30; s++) {
                if (s == 0) {
                    continue;
                }
                double kk = Math.max(0.0D, 1.0D - (s * s) / (32.0D * 32.0D));
                int y = FLOOR + 1 + (int) Math.round(16.0D * Math.sqrt(kk));
                int x = (int) Math.round(dx * s);
                int z = (int) Math.round(dz * s);
                m.put(x, y, z, Blocks.BONE_BLOCK);
            }
        }
    }

    private static void glands(Mason m) {
        for (int k = 0; k < 4; k++) {
            double a = Math.PI / 4.0D + k * Math.PI / 2.0D;
            int cx = (int) Math.round(Math.cos(a) * 27.2D);
            int cz = (int) Math.round(Math.sin(a) * 27.2D);
            m.put(cx, FLOOR, cz, Blocks.OCHRE_FROGLIGHT);
            for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                int x = cx + d[0], z = cz + d[1];
                double r = Math.hypot(x, z);
                if (r >= 25.0D && r < CHAMBER_RADIUS - 1.5D) {
                    m.put(x, FLOOR, z, Blocks.LIME_STAINED_GLASS);
                }
            }
        }
    }

    private static Block floor() {
        return ModBlocks.BARRIER_FLOORS.get(THEME).block().get();
    }
}
