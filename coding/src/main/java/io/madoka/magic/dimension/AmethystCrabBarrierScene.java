package io.madoka.magic.dimension;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.AmethystClusterBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CaveVines;
import net.minecraft.world.level.block.GrowingPlantHeadBlock;
import net.minecraft.world.level.block.state.BlockState;

/** 紫晶蟹结界：每场遭遇独立生成一座有完整岩壳的晶洞。 */
final class AmethystCrabBarrierScene {
    static final String THEME = "amethyst_crab";
    private static final int FLOOR_Y = 8;
    private static final int START_Z = -17;
    private static final int CENTER_Z = -3;
    private static final int RADIUS_X = 20;
    private static final int RADIUS_Z = 23;
    private static final int EXTENT_X = 28;
    private static final int EXTENT_Z = 32;
    private static final int TOP = 19;
    private static final double OUTER_EDGE = 1.55D;
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private static final BlockState BASALT = Blocks.SMOOTH_BASALT.defaultBlockState();
    private static final BlockState CALCITE = Blocks.CALCITE.defaultBlockState();
    private static final BlockState AMETHYST = Blocks.AMETHYST_BLOCK.defaultBlockState();
    private static final BlockState TUFF = Blocks.TUFF.defaultBlockState();
    private static final BlockState MOSS = Blocks.MOSS_BLOCK.defaultBlockState();
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final BlockState WATER = Blocks.WATER.defaultBlockState();
    private static final BlockState MARKER = Blocks.BUDDING_AMETHYST.defaultBlockState();
    private static final BlockState VINE_TIP = Blocks.CAVE_VINES.defaultBlockState()
            .setValue(GrowingPlantHeadBlock.AGE, GrowingPlantHeadBlock.MAX_AGE).setValue(CaveVines.BERRIES, true);
    private static final BlockState VINE_BODY = Blocks.CAVE_VINES_PLANT.defaultBlockState();
    private static final Direction[] FACES = Direction.values();

    private AmethystCrabBarrierScene() {}

    static BlockPos playerPoint(BlockPos anchor) {
        return anchor.atY(FLOOR_Y + 1).offset(0, 0, START_Z);
    }

    static BlockPos arenaPoint(BlockPos anchor) {
        return anchor.atY(FLOOR_Y + 1);
    }

    static boolean isBuilt(ServerLevel level, BlockPos anchor) {
        return level.getBlockState(markerPoint(anchor)).is(MARKER.getBlock());
    }

    private static BlockPos markerPoint(BlockPos anchor) {
        return anchor.atY(FLOOR_Y - 2);
    }

    static void apply(ServerLevel level, BlockPos anchor, long seed) {
        if (isBuilt(level, anchor)) {
            return;
        }
        seed = mix(seed ^ anchor.asLong());
        double phase = unit(seed) * 2.0D * Math.PI;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int z = CENTER_Z - EXTENT_Z; z <= CENTER_Z + EXTENT_Z; z++) {
            for (int x = -EXTENT_X; x <= EXTENT_X; x++) {
                double base = footprint(x, z, phase);
                if (base >= OUTER_EDGE) {
                    continue;
                }
                int wx = anchor.getX() + x;
                int wz = anchor.getZ() + z;
                boolean pool = base < 1.0D && poolDistance(x, z) <= 1.0D;
                // 岩座与旧版平坦基底接合；水池深一格，水面与岸边地面同高。
                for (int y = 4; y < FLOOR_Y; y++) {
                    level.setBlock(pos.set(wx, y, wz), pool && y == FLOOR_Y - 1 ? TUFF : BASALT, FLAGS);
                }
                BlockState floor = base >= 1.0D ? shell(base, seed, x, 0, z)
                        : pool ? WATER : floor(seed, base, x, z);
                level.setBlock(pos.set(wx, FLOOR_Y, wz), floor, FLAGS);
                for (int dy = 1; dy <= TOP; dy++) {
                    double score = base + roof(dy);
                    if (score >= OUTER_EDGE) {
                        break;
                    }
                    pos.set(wx, FLOOR_Y + dy, wz);
                    if (score >= 1.0D) {
                        level.setBlock(pos, shell(score, seed, x, dy, z), FLAGS);
                    } else if (!level.getBlockState(pos).isAir()) {
                        level.setBlock(pos, AIR, FLAGS);
                    }
                }
            }
        }
        decorate(level, anchor, seed, phase);
        // 最后写入掩埋的标记。旧存档里已开始的平地遭遇不会被误判成洞穴。
        level.setBlock(markerPoint(anchor), MARKER, FLAGS);
    }

    private static double footprint(int x, int z, double phase) {
        double nx = x / (double) RADIUS_X;
        double nz = (z - CENTER_Z) / (double) RADIUS_Z;
        double angle = Math.atan2(nz, nx);
        double ripple = 1.0D + 0.09D * Math.sin(3.0D * angle + phase)
                + 0.055D * Math.cos(5.0D * angle - phase);
        return (nx * nx + nz * nz) * ripple;
    }

    private static double roof(int dy) {
        double bend = Math.max(0, dy - 5) / 10.0D;
        return bend * bend;
    }

    private static double poolDistance(int x, int z) {
        double px = (x - 10.0D + 0.20D * (z + 4)) / 4.0D;
        double pz = (z + 4) / 5.0D;
        return px * px + pz * pz;
    }

    private static BlockState shell(double score, long seed, int x, int y, int z) {
        if (score < 1.13D) {
            return unit(hash(seed, x, y, z)) < 0.08D ? CALCITE : AMETHYST;
        }
        return score < 1.26D ? CALCITE : BASALT;
    }

    private static BlockState floor(long seed, double edge, int x, int z) {
        // 埋在地面里的灯不挡走位，给入口与主洞的低处补光。
        if ((Math.abs(x) == 3 && (z == START_Z || z == -7))
                || (Math.abs(x) == 5 && (z == 1 || z == 7)) || (x == 8 && z == -10)) {
            return Blocks.VERDANT_FROGLIGHT.defaultBlockState();
        }
        double roll = unit(hash(seed, x, 0, z));
        if (poolDistance(x, z) < 1.55D || edge > 0.80D) {
            if (roll < 0.55D) return MOSS;
            if (roll < 0.75D) return Blocks.MOSSY_COBBLESTONE.defaultBlockState();
        }
        if (roll < 0.16D) return AMETHYST;
        return roll < 0.36D ? Blocks.ANDESITE.defaultBlockState() : TUFF;
    }

    private static void decorate(ServerLevel level, BlockPos anchor, long seed, double phase) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int z = CENTER_Z - EXTENT_Z; z <= CENTER_Z + EXTENT_Z; z++) {
            for (int x = -EXTENT_X; x <= EXTENT_X; x++) {
                double base = footprint(x, z, phase);
                if (base >= 1.0D) continue;
                for (int dy = TOP - 1; dy >= 2; dy--) {
                    double score = base + roof(dy);
                    if (score >= 1.0D || score < 0.72D) continue;
                    long choice = hash(seed ^ 0xA17E57L, x, dy, z);
                    double roll = unit(choice);
                    if (roll >= 0.28D) continue;
                    pos.set(anchor.getX() + x, FLOOR_Y + dy, anchor.getZ() + z);
                    if (!level.getBlockState(pos).isAir()) continue;
                    if (roll < 0.026D && dy >= 8 && base + roof(dy + 1) >= 1.0D
                            && hangVine(level, pos, 2 + (int) ((choice >>> 32) & 1L))) {
                        continue;
                    }
                    // 优先从一个随机面开始找支撑，使晶簇朝着洞腔生长而不是统一朝向。
                    int first = (int) ((choice >>> 32) % FACES.length);
                    for (int i = 0; i < FACES.length; i++) {
                        Direction towardsWall = FACES[(first + i) % FACES.length];
                        if (towardsWall == Direction.DOWN) continue;
                        BlockPos support = pos.relative(towardsWall);
                        if (!level.getBlockState(support).is(Blocks.AMETHYST_BLOCK)) continue;
                        Block bud = roll < 0.14D ? Blocks.AMETHYST_CLUSTER
                                : roll < 0.22D ? Blocks.LARGE_AMETHYST_BUD : Blocks.MEDIUM_AMETHYST_BUD;
                        level.setBlock(pos, bud.defaultBlockState()
                                .setValue(AmethystClusterBlock.FACING, towardsWall.getOpposite()), FLAGS);
                        break;
                    }
                }
            }
        }
    }

    private static boolean hangVine(ServerLevel level, BlockPos top, int length) {
        BlockPos support = top.above();
        if (!level.getBlockState(support).isFaceSturdy(level, support, Direction.DOWN)) return false;
        for (int i = 1; i < length; i++) {
            if (!level.getBlockState(top.below(i)).isAir()) return false;
        }
        for (int i = 0; i < length; i++) {
            level.setBlock(top.below(i), i == length - 1 ? VINE_TIP : VINE_BODY, FLAGS);
        }
        return true;
    }

    private static long hash(long seed, int x, int y, int z) {
        return mix(seed ^ x * 0x9E3779B97F4A7C15L ^ y * 0xD1B54A32D192ED03L ^ z * 0xC2B2AE3D27D4EB4FL);
    }

    private static long mix(long value) {
        value = (value ^ (value >>> 30)) * 0xBF58476D1CE4E5B9L;
        value = (value ^ (value >>> 27)) * 0x94D049BB133111EBL;
        return value ^ (value >>> 31);
    }

    private static double unit(long value) {
        return (value & 0xFFFFFFL) / (double) 0x1000000L;
    }
}
