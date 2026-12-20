package io.madoka.magic.dimension;

import io.madoka.magic.entity.BarrierTreeEntity;
import io.madoka.magic.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.Set;

/**
 * 悼亡的魔女（wither）的结界场景：下沉灰烬盆地、断裂台地、碎石主路与中央圆形墓台。
 *
 * <p>结构相对竞技场锚点（x/z 中心，y=0）固定：底部 y=4 灰烬层，断裂台地各自随机在 7–13，
 * 出生台在 z=-96（顶面 y=12），主路从 z=-90 走到 z=-27，竞技场半径 20（地面 y=10），
 * 墓台上方罩一层凋零打不破的石穹顶。凋零玫瑰由 {@code MourningWitchCombat} 在场景地面上散布。</p>
 */
public final class WitherBarrierScene {
    public static final String THEME = "wither";

    private static final int BOTTOM_Y = WitherSceneLayout.BOTTOM_Y;
    private static final int ARENA_Y = WitherSceneLayout.ARENA_Y;
    private static final int ARENA_RADIUS = WitherSceneLayout.ARENA_RADIUS;
    private static final int APRON_RADIUS = WitherSceneLayout.APRON_RADIUS;
    private static final int SPAWN_OFFSET = WitherSceneLayout.SPAWN_OFFSET;
    private static final int SPAWN_Y = WitherSceneLayout.SPAWN_Y;
    private static final int WALL_TOP = WitherSceneLayout.WALL_TOP;
    private static final int DOME_RADIUS = WitherSceneLayout.DOME_RADIUS;
    private static final int DOME_TOP = WitherSceneLayout.DOME_TOP;

    private static final Block MARKER = Blocks.CRYING_OBSIDIAN;
    /** 掉到灰烬底（脚部 y 低于此值）时送回主路/竞技场。 */
    public static final double RESCUE_Y = 7.0D;
    private static final Set<Block> PLANTABLE_GROUND = Set.of(
            Blocks.DEEPSLATE, Blocks.DEEPSLATE_TILES, Blocks.CRACKED_DEEPSLATE_TILES,
            Blocks.COBBLED_DEEPSLATE, Blocks.BLACKSTONE, Blocks.TUFF, Blocks.GRAVEL,
            Blocks.SOUL_SOIL, Blocks.SOUL_SAND, Blocks.BASALT, Blocks.SMOOTH_BASALT);

    private WitherBarrierScene() {}

    public static BlockPos playerPoint(BlockPos anchor) {
        return anchor.offset(0, SPAWN_Y + 1, -SPAWN_OFFSET);
    }

    /** 竞技场地面中心：首领生成与出口门使用，避免被穹顶顶面抢走高度。 */
    public static BlockPos arenaFloorPoint(BlockPos anchor) {
        return anchor.offset(0, ARENA_Y + 1, 0);
    }

    public static boolean isBuilt(ServerLevel level, BlockPos anchor) {
        return level.getBlockState(anchor.offset(0, ARENA_Y - 1, 0)).is(MARKER);
    }

    /** 穹顶顶心的哭泣黑曜石兼作旧场景升级标记。 */
    private static boolean isDomeBuilt(ServerLevel level, BlockPos anchor) {
        return level.getBlockState(anchor.offset(0, DOME_TOP, 0)).is(MARKER);
    }

    /** 场景地面：允许凋零玫瑰落脚。 */
    public static boolean isPlantableGround(ServerLevel level, BlockPos below) {
        BlockState state = level.getBlockState(below);
        return state.is(floorBlock()) || PLANTABLE_GROUND.contains(state.getBlock());
    }

    private static Block floorBlock() {
        return ModBlocks.BARRIER_FLOORS.get(THEME).block().get();
    }

    /** 主路与出生台上不长玫瑰。 */
    public static boolean isRoseExcluded(BlockPos anchor, BlockPos pos) {
        return WitherSceneLayout.roseExcluded(pos.getX() - anchor.getX(), pos.getZ() - anchor.getZ());
    }

    /** 玫瑰只长在实心场景地面上：拒绝穹顶表面、灰烬底、装饰和单层浮空碎块。 */
    public static boolean isRoseGround(ServerLevel level, BlockPos anchor, BlockPos flower) {
        BlockPos below = flower.below();
        if (!isPlantableGround(level, below) || flower.getY() < 8) {
            return false;
        }
        int dx = flower.getX() - anchor.getX();
        int dz = flower.getZ() - anchor.getZ();
        if (WitherSceneLayout.underDome(dx, dz) && flower.getY() > ARENA_Y + 1) {
            return false;
        }
        return flower.getY() >= ARENA_Y + 1 || !level.getBlockState(below.below()).isAir();
    }

    /** 穹顶下用墓台地面，穹顶外按实际地表高度找玫瑰落点。 */
    public static int roseGroundY(ServerLevel level, BlockPos anchor, int x, int z) {
        int dx = x - anchor.getX();
        int dz = z - anchor.getZ();
        if (WitherSceneLayout.underDome(dx, dz)) {
            return anchor.getY() + ARENA_Y + 1;
        }
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
    }

    /** 掉到灰烬底后的传回点：出生台、最近的主路点或竞技场中心。 */
    public static BlockPos rescuePoint(BlockPos anchor, net.minecraft.world.phys.Vec3 player) {
        int dz = (int) Math.floor(player.z) - anchor.getZ();
        return switch (WitherSceneLayout.rescueKind(dz)) {
            case WitherSceneLayout.RESCUE_SPAWN -> playerPoint(anchor);
            case WitherSceneLayout.RESCUE_ROUTE -> {
                int routeZ = WitherSceneLayout.rescueRouteZ(dz);
                yield anchor.offset(WitherSceneLayout.routeX(routeZ),
                        WitherSceneLayout.routeY(routeZ) + 1, routeZ);
            }
            default -> anchor.offset(0, ARENA_Y + 1, 0);
        };
    }

    static void apply(ServerLevel level, BlockPos anchor, long seed) {
        if (isBuilt(level, anchor)) {
            // 只修补出生台，避免重复生成枯树实体；旧场景补穹顶与接地台地。
            buildSpawnPlatform(level, anchor, seed);
            if (!isDomeBuilt(level, anchor)) {
                groundPlateaus(level, anchor, seed);
                buildDome(level, anchor, seed);
            }
            return;
        }
        long sceneSeed = seed;
        long started = System.nanoTime();
        preload(level, anchor);
        buildBase(level, anchor, sceneSeed);
        buildFractures(level, anchor, sceneSeed);
        groundPlateaus(level, anchor, sceneSeed);
        buildSpawn(level, anchor, sceneSeed);
        buildRoute(level, anchor, sceneSeed);
        buildArena(level, anchor, sceneSeed);
        decorate(level, anchor, sceneSeed);
        level.setBlock(anchor.offset(0, ARENA_Y - 1, 0), MARKER.defaultBlockState(), Block.UPDATE_CLIENTS);
        io.madoka.magic.spell.SpellRegistry.LOGGER.info(
                "[madoka_magic] wither barrier scene built in {} ms",
                (System.nanoTime() - started) / 1_000_000L);
    }

    private static void preload(ServerLevel level, BlockPos anchor) {
        int minX = anchor.getX() - 48;
        int maxX = anchor.getX() + 48;
        int minZ = anchor.getZ() - 100;
        int maxZ = anchor.getZ() + 32;
        for (int cx = minX >> 4; cx <= maxX >> 4; cx++) {
            for (int cz = minZ >> 4; cz <= maxZ >> 4; cz++) {
                level.getChunk(cx, cz);
            }
        }
    }

    private static void buildBase(ServerLevel level, BlockPos anchor, long seed) {
        for (int dz = -100; dz <= 32; dz++) {
            for (int dx = -48; dx <= 48; dx++) {
                Block block = pick(seed, dx, dz, Blocks.SOUL_SOIL, Blocks.GRAVEL,
                        Blocks.BLACKSTONE, Blocks.TUFF);
                set(level, anchor, dx, BOTTOM_Y, dz, block);
            }
        }
    }

    private static void buildFractures(ServerLevel level, BlockPos anchor, long seed) {
        for (int gx = -4; gx <= 4; gx++) {
            for (int gz = -9; gz <= 2; gz++) {
                int x0 = gx * WitherSceneLayout.CELL;
                int z0 = gz * WitherSceneLayout.CELL;
                int height = WitherSceneLayout.plateauHeight(seed, gx, gz);
                for (int x = x0 + 1; x <= x0 + 10; x++) {
                    for (int z = z0 + 1; z <= z0 + 10; z++) {
                        if (Math.abs(x) > 48 || z < -100 || z > 32) {
                            continue;
                        }
                        double distanceSqr = (double) x * x + (double) z * z;
                        if (distanceSqr <= 31.0D * 31.0D
                                || WitherSceneLayout.inRouteCorridor(x, z)
                                || WitherSceneLayout.inSpawnArea(x, z)) {
                            continue;
                        }
                        boolean edge = x == x0 + 1 || x == x0 + 10 || z == z0 + 1 || z == z0 + 10;
                        if (edge && WitherSceneLayout.hash(seed ^ 0xA5A5A5A5L, x, z) < 0.35F) {
                            continue;
                        }
                        if (WitherSceneLayout.hash(seed ^ 0x5EEDL, x, z) < 0.06F) {
                            continue;
                        }
                        Block top = pick(seed ^ 0xC0FFEEL, x, z, Blocks.DEEPSLATE_TILES,
                                Blocks.CRACKED_DEEPSLATE_TILES, Blocks.BLACKSTONE);
                        Block body = pick(seed ^ 0xBEEFL, x, z, Blocks.DEEPSLATE,
                                Blocks.COBBLED_DEEPSLATE, Blocks.BLACKSTONE);
                        set(level, anchor, x, height, z, top);
                        set(level, anchor, x, height - 1, z, body);
                        set(level, anchor, x, height - 2, z, body);
                    }
                }
            }
        }
        buildFloatingDebris(level, anchor, seed);
        buildCellSteps(level, anchor, seed);
    }

    private static void buildFloatingDebris(ServerLevel level, BlockPos anchor, long seed) {
        for (int i = 0; i < 18; i++) {
            int dx = (int) ((WitherSceneLayout.hash(seed ^ 0xD3B1L, i, 1) * 2.0F - 1.0F) * 44.0F);
            int dz = -96 + (int) (WitherSceneLayout.hash(seed ^ 0xD3B1L, i, 2) * 124.0F);
            int y = 6 + (int) (WitherSceneLayout.hash(seed ^ 0xD3B1L, i, 3) * 4.0F);
            double distanceSqr = (double) dx * dx + (double) dz * dz;
            if (distanceSqr <= 31.0D * 31.0D
                    || WitherSceneLayout.inRouteCorridor(dx, dz)
                    || WitherSceneLayout.inSpawnArea(dx, dz)) {
                continue;
            }
            Block block = pick(seed ^ 0xD3B1L, dx, dz, Blocks.DEEPSLATE, Blocks.CRACKED_DEEPSLATE_TILES);
            set(level, anchor, dx, y, dz, block);
            if (WitherSceneLayout.hash(seed ^ 0xD3B2L, i, 4) > 0.5F) {
                set(level, anchor, dx + 1, y, dz, block);
                set(level, anchor, dx, y, dz + 1, block);
            }
        }
    }

    /** 在相邻台地高差 2–6 格时，于两块之间的裂口里砌可跳的台阶；5–6 格再削低高侧边缘。 */
    private static void buildCellSteps(ServerLevel level, BlockPos anchor, long seed) {
        for (int gx = -4; gx <= 4; gx++) {
            for (int gz = -9; gz <= 2; gz++) {
                int x0 = gx * WitherSceneLayout.CELL;
                int z0 = gz * WitherSceneLayout.CELL;
                int height = WitherSceneLayout.plateauHeight(seed, gx, gz);
                stepToward(level, anchor, seed, gx, gz, x0, z0, height, 1, 0);
                stepToward(level, anchor, seed, gx, gz, x0, z0, height, -1, 0);
                stepToward(level, anchor, seed, gx, gz, x0, z0, height, 0, 1);
                stepToward(level, anchor, seed, gx, gz, x0, z0, height, 0, -1);
            }
        }
    }

    private static void stepToward(ServerLevel level, BlockPos anchor, long seed,
                                   int gx, int gz, int x0, int z0, int lower,
                                   int dirX, int dirZ) {
        int higher = WitherSceneLayout.plateauHeight(seed, gx + dirX, gz + dirZ);
        if (higher - lower < 2) {
            return;
        }
        for (int offset = -1; offset <= 1; offset++) {
            int edgeX = dirX > 0 ? x0 + 10 : dirX < 0 ? x0 + 1 : x0 + 6 + offset;
            int edgeZ = dirZ > 0 ? z0 + 10 : dirZ < 0 ? z0 + 1 : z0 + 6 + offset;
            int gap1X = edgeX + dirX;
            int gap1Z = edgeZ + dirZ;
            int gap2X = gap1X + dirX;
            int gap2Z = gap1Z + dirZ;
            int highX = gap2X + dirX;
            int highZ = gap2Z + dirZ;
            if (!inSceneBounds(edgeX, edgeZ) || !inSceneBounds(gap1X, gap1Z)
                    || !inSceneBounds(gap2X, gap2Z) || !inSceneBounds(highX, highZ)
                    || level.getBlockState(anchor.offset(edgeX, lower, edgeZ)).isAir()
                    || level.getBlockState(anchor.offset(highX, higher, highZ)).isAir()) {
                continue;
            }
            int[] steps = WitherSceneLayout.crackSteps(lower, higher);
            set(level, anchor, edgeX, lower + 1, edgeZ, Blocks.COBBLED_DEEPSLATE);
            stepColumn(level, anchor, gap1X, gap1Z, steps[0]);
            stepColumn(level, anchor, gap2X, gap2Z, steps[1]);
            if (WitherSceneLayout.carveHighEdge(lower, higher)
                    && isPlateauTop(level.getBlockState(anchor.offset(highX, higher, highZ)))) {
                set(level, anchor, highX, higher, highZ, Blocks.AIR);
                stepColumn(level, anchor, highX, highZ, higher - 1);
            }
        }
    }

    private static void stepColumn(ServerLevel level, BlockPos anchor, int x, int z, int top) {
        if (!inSceneBounds(x, z)) {
            return;
        }
        for (int y = BOTTOM_Y + 1; y <= top; y++) {
            set(level, anchor, x, y, z, Blocks.COBBLED_DEEPSLATE);
        }
    }

    /** 台地接地：把每块台地暴露在裂口里的边缘补到灰烬底；按实际顶面扫描，旧场景也能补。 */
    private static void groundPlateaus(ServerLevel level, BlockPos anchor, long seed) {
        for (int gx = -4; gx <= 4; gx++) {
            for (int gz = -9; gz <= 2; gz++) {
                int x0 = gx * WitherSceneLayout.CELL;
                int z0 = gz * WitherSceneLayout.CELL;
                boolean[][] solid = new boolean[12][12];
                int[][] top = new int[12][12];
                for (int lx = 1; lx <= 10; lx++) {
                    for (int lz = 1; lz <= 10; lz++) {
                        int x = x0 + lx;
                        int z = z0 + lz;
                        if (!plateauColumnAllowed(x, z)) {
                            continue;
                        }
                        int height = plateauTop(level, anchor, x, z);
                        if (height >= 0) {
                            solid[lx][lz] = true;
                            top[lx][lz] = height;
                        }
                    }
                }
                for (int lx = 1; lx <= 10; lx++) {
                    for (int lz = 1; lz <= 10; lz++) {
                        if (!solid[lx][lz]) {
                            continue;
                        }
                        boolean edge = lx == 1 || lx == 10 || lz == 1 || lz == 10
                                || !solid[lx - 1][lz] || !solid[lx + 1][lz]
                                || !solid[lx][lz - 1] || !solid[lx][lz + 1];
                        if (!edge) {
                            continue;
                        }
                        int x = x0 + lx;
                        int z = z0 + lz;
                        Block body = pick(seed ^ 0xBEEFL, x, z, Blocks.DEEPSLATE,
                                Blocks.COBBLED_DEEPSLATE, Blocks.BLACKSTONE);
                        for (int y = BOTTOM_Y + 1; y <= top[lx][lz] - 3; y++) {
                            set(level, anchor, x, y, z, body);
                        }
                    }
                }
            }
        }
    }

    private static boolean plateauColumnAllowed(int x, int z) {
        if (Math.abs(x) > 48 || z < -100 || z > 32) {
            return false;
        }
        double distanceSqr = (double) x * x + (double) z * z;
        return distanceSqr > 31.0D * 31.0D
                && !WitherSceneLayout.inRouteCorridor(x, z)
                && !WitherSceneLayout.inSpawnArea(x, z);
    }

    /** 用台地「顶块 + 两层身块」的固定叠层找出实际顶面，兼容旧场景。 */
    private static int plateauTop(ServerLevel level, BlockPos anchor, int x, int z) {
        for (int y = 13; y >= 7; y--) {
            if (!isPlateauTop(level.getBlockState(anchor.offset(x, y, z)))) {
                continue;
            }
            if (isPlateauBody(level.getBlockState(anchor.offset(x, y - 1, z)))
                    && isPlateauBody(level.getBlockState(anchor.offset(x, y - 2, z)))) {
                return y;
            }
        }
        return -1;
    }

    private static boolean isPlateauTop(BlockState state) {
        return state.is(Blocks.DEEPSLATE_TILES) || state.is(Blocks.CRACKED_DEEPSLATE_TILES)
                || state.is(Blocks.BLACKSTONE);
    }

    private static boolean isPlateauBody(BlockState state) {
        return state.is(Blocks.DEEPSLATE) || state.is(Blocks.COBBLED_DEEPSLATE)
                || state.is(Blocks.BLACKSTONE);
    }

    private static boolean inSceneBounds(int dx, int dz) {
        return Math.abs(dx) <= 48 && dz >= -100 && dz <= 32;
    }

    private static void buildSpawn(ServerLevel level, BlockPos anchor, long seed) {
        buildSpawnPlatform(level, anchor, seed);
        BlockPos center = anchor.offset(0, 0, -SPAWN_OFFSET);
        BarrierTreeEntity.spawn(level, center.offset(-4, SPAWN_Y + 1, -4),
                WitherSceneLayout.hash(seed ^ 0x7EE2L, -4, -4) * 360.0F);
    }

    private static void buildSpawnPlatform(ServerLevel level, BlockPos anchor, long seed) {
        BlockPos center = anchor.offset(0, 0, -SPAWN_OFFSET);
        for (int dz = -6; dz <= 6; dz++) {
            for (int dx = -6; dx <= 6; dx++) {
                if (Math.abs(dx) == 6 && Math.abs(dz) == 6) {
                    continue;
                }
                if ((Math.abs(dx) == 6 || Math.abs(dz) == 6)
                        && WitherSceneLayout.hash(seed ^ 0x5A1L, dx, dz) < 0.3F) {
                    continue;
                }
                set(level, center, dx, SPAWN_Y, dz, Blocks.DEEPSLATE_TILES);
                set(level, center, dx, SPAWN_Y - 1, dz, Blocks.COBBLED_DEEPSLATE);
            }
        }
        // 边缘矮护墙，南向留出主路出口。
        for (int dz = -6; dz <= 6; dz++) {
            for (int dx = -6; dx <= 6; dx++) {
                if (Math.abs(dx) != 6 && Math.abs(dz) != 6) {
                    continue;
                }
                if (dz == 6 && Math.abs(dx) <= 2) {
                    continue;
                }
                if (WitherSceneLayout.hash(seed ^ 0x5A2L, dx, dz) < 0.35F) {
                    continue;
                }
                set(level, center, dx, SPAWN_Y + 1, dz, Blocks.COBBLED_DEEPSLATE);
            }
        }
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int y = BOTTOM_Y + 1; y < SPAWN_Y - 1; y++) {
                    set(level, center, dx, y, dz, Blocks.BLACKSTONE);
                }
            }
        }
        for (int side : new int[]{-4, 4}) {
            for (int y = SPAWN_Y + 1; y <= SPAWN_Y + 4; y++) {
                set(level, center, side, y, 6, Blocks.POLISHED_BLACKSTONE_BRICKS);
            }
            set(level, center, side, SPAWN_Y + 5, 6, Blocks.SOUL_LANTERN);
        }
        set(level, center, -5, SPAWN_Y + 1, -4, Blocks.CRACKED_DEEPSLATE_TILES);
        set(level, center, -5, SPAWN_Y + 2, -4, Blocks.CHISELED_POLISHED_BLACKSTONE);
        set(level, center, 4, SPAWN_Y + 1, -2, Blocks.GRAVEL);
        BlockPos bush = center.offset(4, SPAWN_Y + 2, -2);
        if (Blocks.DEAD_BUSH.defaultBlockState().canSurvive(level, bush)) {
            setAbsolute(level, bush.getX(), bush.getY(), bush.getZ(), Blocks.DEAD_BUSH);
        }
    }

    private static void buildRoute(ServerLevel level, BlockPos anchor, long seed) {
        for (int dz = WitherSceneLayout.ROUTE_START; dz <= WitherSceneLayout.ROUTE_END; dz++) {
            int centerX = WitherSceneLayout.routeX(dz);
            int surface = WitherSceneLayout.routeY(dz);
            for (int dx = -WitherSceneLayout.ROUTE_HALF_WIDTH; dx <= WitherSceneLayout.ROUTE_HALF_WIDTH; dx++) {
                int x = centerX + dx;
                boolean edge = Math.abs(dx) == WitherSceneLayout.ROUTE_HALF_WIDTH;
                Block top = edge ? Blocks.DEEPSLATE_TILES
                        : pick(seed ^ 0x709L, x, dz, Blocks.GRAVEL, Blocks.COBBLED_DEEPSLATE,
                                Blocks.CRACKED_DEEPSLATE_TILES);
                set(level, anchor, x, surface, dz, top);
                set(level, anchor, x, surface - 1, dz, Blocks.COBBLED_DEEPSLATE);
            }
            if (Math.floorMod(dz, 8) == 0) {
                for (int dz2 = -1; dz2 <= 1; dz2++) {
                    for (int dx2 = -1; dx2 <= 1; dx2++) {
                        for (int y = BOTTOM_Y + 1; y < surface; y++) {
                            set(level, anchor, centerX + dx2, y, dz + dz2, Blocks.COBBLED_DEEPSLATE);
                        }
                    }
                }
                if (dz < -30 && dz > -86) {
                    // Two-step return stairs on both sides, one block below the route each.
                    for (int side : new int[]{-1, 1}) {
                        int inner = centerX + side * 3;
                        int outer = centerX + side * 4;
                        for (int y = BOTTOM_Y + 1; y <= surface - 1; y++) {
                            set(level, anchor, inner, y, dz, Blocks.COBBLED_DEEPSLATE);
                        }
                        for (int y = BOTTOM_Y + 1; y <= surface - 2; y++) {
                            set(level, anchor, outer, y, dz, Blocks.COBBLED_DEEPSLATE);
                        }
                    }
                }
            }
            if (dz < -86 && dz > -30 && Math.floorMod(dz, 2) == 0
                    && Math.floorMod(dz, 8) != 0) {
                for (int side : new int[]{-1, 1}) {
                    int x = centerX + side * WitherSceneLayout.ROUTE_HALF_WIDTH;
                    if (WitherSceneLayout.hash(seed ^ 0xC0B1L, x, dz) > 0.25F) {
                        set(level, anchor, x, surface + 1, dz, Blocks.COBBLED_DEEPSLATE);
                    }
                }
            }
        }
    }

    private static void buildArena(ServerLevel level, BlockPos anchor, long seed) {
        for (int dz = -APRON_RADIUS; dz <= APRON_RADIUS; dz++) {
            for (int dx = -APRON_RADIUS; dx <= APRON_RADIUS; dx++) {
                double distanceSqr = (double) dx * dx + (double) dz * dz;
                if (distanceSqr > (double) APRON_RADIUS * APRON_RADIUS) {
                    continue;
                }
                // 一层底面 + 外圈挡土墙 + 稀疏支撑柱，避免整块圆盘逐层填充。
                set(level, anchor, dx, ARENA_Y - 1, dz, pick(seed ^ 0xA11L, dx + 1, dz,
                        Blocks.BLACKSTONE, Blocks.DEEPSLATE, Blocks.COBBLED_DEEPSLATE));
                if (distanceSqr > (double) (APRON_RADIUS - 1) * (APRON_RADIUS - 1)) {
                    for (int y = BOTTOM_Y + 1; y < ARENA_Y - 1; y++) {
                        set(level, anchor, dx, y, dz, pick(seed ^ 0xA11L, dx + y, dz,
                                Blocks.BLACKSTONE, Blocks.DEEPSLATE, Blocks.COBBLED_DEEPSLATE));
                    }
                }
                if (distanceSqr <= (double) ARENA_RADIUS * ARENA_RADIUS) {
                    level.setBlock(anchor.offset(dx, ARENA_Y, dz), floorBlock().defaultBlockState(), Block.UPDATE_CLIENTS);
                } else {
                    Block top = WitherSceneLayout.hash(seed ^ 0xA12L, dx, dz) < 0.5F
                            ? Blocks.DEEPSLATE_TILES : Blocks.GRAVEL;
                    set(level, anchor, dx, ARENA_Y, dz, top);
                }
            }
        }
        for (int[] support : new int[][]{{-12, -12}, {12, -12}, {-12, 12}, {12, 12}, {0, 0}}) {
            for (int y = BOTTOM_Y + 1; y < ARENA_Y - 1; y++) {
                set(level, anchor, support[0], y, support[1], Blocks.BLACKSTONE);
            }
        }
        // 竞技场外的平坦缓冲带，接住从主路/裙环走偏的玩家。
        for (int dz = -31; dz <= 31; dz++) {
            for (int dx = -31; dx <= 31; dx++) {
                double distanceSqr = (double) dx * dx + (double) dz * dz;
                if (distanceSqr > (double) APRON_RADIUS * APRON_RADIUS
                        && distanceSqr <= 31.0D * 31.0D) {
                    Block top = WitherSceneLayout.hash(seed ^ 0xA13L, dx, dz) < 0.6F
                            ? Blocks.DEEPSLATE_TILES : Blocks.GRAVEL;
                    set(level, anchor, dx, ARENA_Y, dz, top);
                    for (int y = BOTTOM_Y + 1; y < ARENA_Y; y++) {
                        set(level, anchor, dx, y, dz, pick(seed ^ 0xA14L, dx + y, dz,
                                Blocks.DEEPSLATE, Blocks.COBBLED_DEEPSLATE, Blocks.BLACKSTONE));
                    }
                }
            }
        }
        buildWall(level, anchor, seed);
        buildPillars(level, anchor, seed);
        buildCenterPattern(level, anchor);
        buildDome(level, anchor, seed);
    }

    /** 竞技场上空的凋零穹顶：抛物线石壳、八条肋、顶心哭泣黑曜石与吊灯。 */
    private static void buildDome(ServerLevel level, BlockPos anchor, long seed) {
        for (int dz = -DOME_RADIUS; dz <= DOME_RADIUS; dz++) {
            for (int dx = -DOME_RADIUS; dx <= DOME_RADIUS; dx++) {
                int y = WitherSceneLayout.domeY(dx, dz);
                if (y < 0) {
                    continue;
                }
                int radiusSqr = dx * dx + dz * dz;
                Block block;
                if (radiusSqr <= 2) {
                    block = Blocks.CHISELED_POLISHED_BLACKSTONE;
                } else if (isDomeRib(dx, dz)) {
                    block = Blocks.POLISHED_BLACKSTONE_BRICKS;
                } else {
                    block = pick(seed ^ 0xD04EL, dx, dz, Blocks.DEEPSLATE_TILES,
                            Blocks.CRACKED_DEEPSLATE_TILES, Blocks.BLACKSTONE);
                }
                set(level, anchor, dx, y, dz, block);
            }
        }
        if (level.getBlockState(anchor.offset(0, DOME_TOP - 1, 0)).isAir()) {
            setState(level, anchor, 0, DOME_TOP - 1, 0, hangingLantern());
        }
        // 把穹顶外缘和矮墙之间的缝隙补实，避免穹顶看起来悬空；北门保持通行。
        for (int dz = -DOME_RADIUS; dz <= DOME_RADIUS; dz++) {
            for (int dx = -DOME_RADIUS; dx <= DOME_RADIUS; dx++) {
                double distance = Math.sqrt((double) dx * dx + (double) dz * dz);
                if (distance <= ARENA_RADIUS + 1.5D || distance > DOME_RADIUS
                        || WitherSceneLayout.wallGap(dx, dz)) {
                    continue;
                }
                int top = WitherSceneLayout.domeY(dx, dz);
                for (int y = ARENA_Y; y < top; y++) {
                    set(level, anchor, dx, y, dz, pick(seed ^ 0xD05EL, dx + y, dz,
                            Blocks.DEEPSLATE, Blocks.COBBLED_DEEPSLATE, Blocks.BLACKSTONE));
                }
            }
        }
        for (int i = 0; i < 8; i++) {
            double angle = i * Math.PI / 4.0D;
            int dx = (int) Math.round(Math.cos(angle) * 12.0D);
            int dz = (int) Math.round(Math.sin(angle) * 12.0D);
            int y = WitherSceneLayout.domeY(dx, dz);
            if (y > 0 && level.getBlockState(anchor.offset(dx, y - 1, dz)).isAir()) {
                setState(level, anchor, dx, y - 1, dz, hangingLantern());
            }
        }
        // 最后落顶心标记：穹顶完整建成后才算升级完成。
        set(level, anchor, 0, DOME_TOP, 0, MARKER);
    }

    private static boolean isDomeRib(int dx, int dz) {
        return dx == 0 || dz == 0 || Math.abs(dx) == Math.abs(dz);
    }

    private static BlockState hangingLantern() {
        return Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true);
    }

    private static void setState(ServerLevel level, BlockPos anchor, int dx, int y, int dz,
                                 BlockState state) {
        level.setBlock(anchor.offset(dx, y, dz), state, Block.UPDATE_CLIENTS);
    }

    private static void buildWall(ServerLevel level, BlockPos anchor, long seed) {
        for (int dz = -22; dz <= 22; dz++) {
            for (int dx = -22; dx <= 22; dx++) {
                double distance = Math.sqrt((double) dx * dx + (double) dz * dz);
                if (distance < ARENA_RADIUS + 0.5D || distance > ARENA_RADIUS + 1.5D) {
                    continue;
                }
                if (WitherSceneLayout.wallGap(dx, dz)) {
                    continue;
                }
                int marker = Math.floorMod(dx * 31 + dz * 17, 9);
                for (int y = ARENA_Y + 1; y <= WALL_TOP; y++) {
                    Block block;
                    if (y == WALL_TOP) {
                        block = Blocks.CHISELED_POLISHED_BLACKSTONE;
                    } else if (marker == 0 && WitherSceneLayout.hash(seed ^ 0xB10C4EL, dx, dz) < 0.25F) {
                        block = Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS;
                    } else {
                        block = Blocks.POLISHED_BLACKSTONE_BRICKS;
                    }
                    set(level, anchor, dx, y, dz, block);
                }
                if (marker == 0) {
                    set(level, anchor, dx, ARENA_Y + 2, dz, Blocks.SOUL_LANTERN);
                }
            }
        }
    }

    private static void buildPillars(ServerLevel level, BlockPos anchor, long seed) {
        for (int i = 0; i < 8; i++) {
            double angle = i * Math.PI / 4.0D;
            int dx = (int) Math.round(Math.cos(angle) * 18.0D);
            int dz = (int) Math.round(Math.sin(angle) * 18.0D);
            if (dz < -14 && Math.abs(dx) < 6) {
                continue;
            }
            int height = 2 + (int) (WitherSceneLayout.hash(seed ^ 0x9111L, i, 1) * 5.0F);
            for (int y = ARENA_Y + 1; y <= ARENA_Y + height; y++) {
                Block block = y == ARENA_Y + height && WitherSceneLayout.hash(seed ^ 0x9112L, i, y) > 0.45F
                        ? Blocks.CHISELED_POLISHED_BLACKSTONE
                        : Blocks.POLISHED_BLACKSTONE;
                set(level, anchor, dx, y, dz, block);
            }
        }
    }

    private static void buildCenterPattern(ServerLevel level, BlockPos anchor) {
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                set(level, anchor, dx, ARENA_Y, dz, Blocks.CHISELED_POLISHED_BLACKSTONE);
            }
        }
        for (double angle = 0.0D; angle < Math.PI * 2.0D; angle += 0.06D) {
            int dx = (int) Math.round(Math.cos(angle) * 8.0D);
            int dz = (int) Math.round(Math.sin(angle) * 8.0D);
            set(level, anchor, dx, ARENA_Y, dz, Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS);
        }
    }

    private static void decorate(ServerLevel level, BlockPos anchor, long seed) {
        decorateTrees(level, anchor, seed);
        decorateSteles(level, anchor, seed);
        decorateCrows(level, anchor, seed);
        decorateAsh(level, anchor, seed);
        decorateRuins(level, anchor, seed);
    }

    private static void decorateTrees(ServerLevel level, BlockPos anchor, long seed) {
        int[][] spots = {{-34, -55}, {-28, -20}, {30, -40}, {38, 0},
                {-36, 18}, {26, 24}, {-18, 30}, {44, -70}};
        for (int i = 0; i < spots.length; i++) {
            int dx = spots[i][0];
            int dz = spots[i][1];
            BlockPos surface = surface(level, anchor, dx, dz);
            if (surface == null || distanceSqr(dx, dz) <= 22.0D * 22.0D
                    || !isPlantableGround(level, surface.below()) || !level.isEmptyBlock(surface)) {
                continue;
            }
            BarrierTreeEntity.spawn(level, surface,
                    WitherSceneLayout.hash(seed ^ 0x7EE1L, dx, dz) * 360.0F);
        }
    }

    private static void decorateSteles(ServerLevel level, BlockPos anchor, long seed) {
        for (int i = 0; i < 14; i++) {
            double angle = WitherSceneLayout.hash(seed ^ 0x5711L, i, 1) * Math.PI * 2.0D;
            double radius = 30.0D + WitherSceneLayout.hash(seed ^ 0x5712L, i, 2) * 16.0D;
            int dx = (int) Math.round(Math.cos(angle) * radius);
            int dz = (int) Math.round(Math.sin(angle) * radius);
            BlockPos surface = surface(level, anchor, dx, dz);
            if (surface == null || distanceSqr(dx, dz) <= 24.0D * 24.0D
                    || WitherSceneLayout.inRouteCorridor(dx, dz)
                    || WitherSceneLayout.inSpawnArea(dx, dz)
                    || !isPlantableGround(level, surface.below()) || !level.isEmptyBlock(surface)) {
                continue;
            }
            int height = 3 + (int) (WitherSceneLayout.hash(seed ^ 0x5713L, i, 3) * 4.0F);
            for (int y = 0; y < height; y++) {
                Block block = y == height - 1
                        ? Blocks.CHISELED_POLISHED_BLACKSTONE
                        : pick(seed ^ 0x5714L, dx + y, dz,
                        Blocks.CRACKED_DEEPSLATE_TILES, Blocks.POLISHED_BLACKSTONE_BRICKS);
                setAbsolute(level, surface.getX(), surface.getY() + y, surface.getZ(), block);
            }
            if (i % 4 == 0) {
                setAbsolute(level, surface.getX(), surface.getY() + height, surface.getZ(), Blocks.SOUL_LANTERN);
            }
        }
    }

    private static void decorateCrows(ServerLevel level, BlockPos anchor, long seed) {
        int[][] spots = {{-30, -14}, {32, -6}, {-22, 26}};
        for (int i = 0; i < spots.length; i++) {
            int dx = spots[i][0];
            int dz = spots[i][1];
            BlockPos surface = surface(level, anchor, dx, dz);
            if (surface == null || distanceSqr(dx, dz) <= 24.0D * 24.0D
                    || WitherSceneLayout.inRouteCorridor(dx, dz)
                    || WitherSceneLayout.inSpawnArea(dx, dz)
                    || !isPlantableGround(level, surface.below()) || !level.isEmptyBlock(surface)) {
                continue;
            }
            int x = surface.getX();
            int y = surface.getY();
            int z = surface.getZ();
            setAbsolute(level, x, y, z, Blocks.POLISHED_BLACKSTONE);
            setAbsolute(level, x, y + 1, z, Blocks.COAL_BLOCK);
            setAbsolute(level, x, y + 2, z, Blocks.COAL_BLOCK);
            setAbsolute(level, x, y + 3, z, Blocks.COAL_BLOCK);
            setAbsolute(level, x + 1, y + 3, z, Blocks.POLISHED_BLACKSTONE_WALL);
            setAbsolute(level, x - 1, y + 2, z, Blocks.BLACKSTONE_STAIRS);
            setAbsolute(level, x + 1, y + 2, z, Blocks.BLACKSTONE_STAIRS);
        }
    }

    private static void decorateAsh(ServerLevel level, BlockPos anchor, long seed) {
        for (int i = 0; i < 10; i++) {
            double angle = WitherSceneLayout.hash(seed ^ 0xA541L, i, 1) * Math.PI * 2.0D;
            double radius = 28.0D + WitherSceneLayout.hash(seed ^ 0xA542L, i, 2) * 16.0D;
            int dx = (int) Math.round(Math.cos(angle) * radius);
            int dz = (int) Math.round(Math.sin(angle) * radius);
            BlockPos surface = surface(level, anchor, dx, dz);
            if (surface == null || distanceSqr(dx, dz) <= 24.0D * 24.0D
                    || WitherSceneLayout.inRouteCorridor(dx, dz)
                    || WitherSceneLayout.inSpawnArea(dx, dz)) {
                continue;
            }
            for (int ox = -1; ox <= 1; ox++) {
                for (int oz = -1; oz <= 1; oz++) {
                    BlockPos pos = surface(level, anchor, dx + ox, dz + oz);
                    if (pos == null || !isPlantableGround(level, pos.below()) || !level.isEmptyBlock(pos)) {
                        continue;
                    }
                    setAbsolute(level, pos.getX(), pos.getY(), pos.getZ(),
                            pick(seed ^ 0xA543L, pos.getX(), pos.getZ(), Blocks.GRAVEL, Blocks.TUFF));
                }
            }
            if (WitherSceneLayout.hash(seed ^ 0xA544L, dx, dz) > 0.5F && level.isEmptyBlock(surface.above())) {
                BlockPos bush = new BlockPos(dx + anchor.getX(), surface.getY() + 1, dz + anchor.getZ());
                if (Blocks.DEAD_BUSH.defaultBlockState().canSurvive(level, bush)) {
                    setAbsolute(level, bush.getX(), bush.getY(), bush.getZ(), Blocks.DEAD_BUSH);
                }
            }
        }
    }

    private static void decorateRuins(ServerLevel level, BlockPos anchor, long seed) {
        ruinedWall(level, anchor, seed, -42, 8, true);
        ruinedWall(level, anchor, seed, 36, 18, false);
    }

    private static void ruinedWall(ServerLevel level, BlockPos anchor, long seed,
                                   int startX, int startZ, boolean alongZ) {
        int length = 10 + (int) (WitherSceneLayout.hash(seed ^ 0x1211L, startX, startZ) * 5.0F);
        for (int step = 0; step < length; step++) {
            int dx = alongZ ? startX : startX + step;
            int dz = alongZ ? startZ + step : startZ;
            BlockPos surface = surface(level, anchor, dx, dz);
            if (surface == null) {
                continue;
            }
            int height = 8 + (int) (WitherSceneLayout.hash(seed ^ 0x1212L, dx, dz) * 5.0F);
            for (int y = 0; y < height; y++) {
                if (y >= height - 2 && WitherSceneLayout.hash(seed ^ 0x1213L, dx + y, dz) < 0.45F) {
                    continue;
                }
                Block block = pick(seed ^ 0x1214L, dx + y, dz,
                        Blocks.DEEPSLATE_BRICKS, Blocks.CRACKED_DEEPSLATE_BRICKS, Blocks.DEEPSLATE_TILES);
                setAbsolute(level, surface.getX(), surface.getY() + y, surface.getZ(), block);
            }
        }
    }

    private static BlockPos surface(ServerLevel level, BlockPos anchor, int dx, int dz) {
        if (Math.abs(dx) > 48 || dz < -100 || dz > 32) {
            return null;
        }
        int x = anchor.getX() + dx;
        int z = anchor.getZ() + dz;
        return new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
    }

    private static double distanceSqr(int dx, int dz) {
        return (double) dx * dx + (double) dz * dz;
    }

    private static void setAbsolute(ServerLevel level, int x, int y, int z, Block block) {
        level.setBlock(new BlockPos(x, y, z), block.defaultBlockState(), Block.UPDATE_CLIENTS);
    }

    private static void set(ServerLevel level, BlockPos anchor, int dx, int y, int dz, Block block) {
        level.setBlock(anchor.offset(dx, y, dz), block.defaultBlockState(), Block.UPDATE_CLIENTS);
    }

    private static Block pick(long seed, int x, int z, Block... options) {
        int index = (int) (WitherSceneLayout.hash(seed, x, z) * options.length);
        return options[Math.min(options.length - 1, Math.max(0, index))];
    }
}
