package io.madoka.magic.dimension;

/** Pure layout math for the wither barrier; no Minecraft classes, so it can be checked by plain Java. */
public final class WitherSceneLayout {
    public static final int BOTTOM_Y = 4;
    public static final int ARENA_Y = 10;
    public static final int ARENA_RADIUS = 20;
    public static final int APRON_RADIUS = 27;
    public static final int SPAWN_OFFSET = 96;
    public static final int SPAWN_Y = 12;
    public static final int WALL_TOP = ARENA_Y + 3;
    public static final int DOME_RADIUS = 22;
    public static final int DOME_HEIGHT = 10;
    public static final int DOME_TOP = WALL_TOP + DOME_HEIGHT;
    public static final int CELL = 12;
    public static final int ROUTE_START = -90;
    public static final int ROUTE_END = -27;
    public static final int ROUTE_HALF_WIDTH = 2;
    public static final int ROUTE_CORRIDOR = 4;
    public static final int WALL_GAP_END = -18;
    public static final int WALL_GAP_HALF_WIDTH = 3;

    private WitherSceneLayout() {}

    public static int routeX(int dz) {
        return (int) Math.round(Math.sin((dz + SPAWN_OFFSET) * Math.PI / 69.0D) * 6.0D);
    }

    public static int routeY(int dz) {
        return dz >= -78 ? ARENA_Y : ARENA_Y + (int) Math.ceil((-78 - dz) / 6.0D);
    }

    public static boolean inRouteCorridor(int dx, int dz) {
        return dz >= ROUTE_START && dz <= ROUTE_END && Math.abs(dx - routeX(dz)) <= ROUTE_CORRIDOR;
    }

    public static boolean inSpawnArea(int dx, int dz) {
        return Math.abs(dx) <= 7 && Math.abs(dz + SPAWN_OFFSET) <= 7;
    }

    public static boolean inArena(double dx, double dz) {
        return dx * dx + dz * dz <= (double) ARENA_RADIUS * ARENA_RADIUS;
    }

    public static boolean inApron(double dx, double dz) {
        double distance = dx * dx + dz * dz;
        return distance > (double) ARENA_RADIUS * ARENA_RADIUS
                && distance <= (double) APRON_RADIUS * APRON_RADIUS;
    }

    public static boolean roseExcluded(int dx, int dz) {
        return inRouteCorridor(dx, dz) || inSpawnArea(dx, dz);
    }

    public static boolean wallGap(int dx, int dz) {
        return dz <= WALL_GAP_END && Math.abs(dx) <= WALL_GAP_HALF_WIDTH;
    }

    public static final int RESCUE_SPAWN = 0;
    public static final int RESCUE_ROUTE = 1;
    public static final int RESCUE_ARENA = 2;

    public static int rescueKind(int dz) {
        if (dz < ROUTE_START) {
            return RESCUE_SPAWN;
        }
        if (dz <= ROUTE_END) {
            return RESCUE_ROUTE;
        }
        return RESCUE_ARENA;
    }

    public static int rescueRouteZ(int dz) {
        return Math.max(ROUTE_START, Math.min(ROUTE_END, dz));
    }

    public static int plateauHeight(long seed, int gx, int gz) {
        return 7 + (int) (hash(seed ^ 0x57495448L, gx, gz) * 7.0F);
    }

    /** Parabolic dome shell height at a column; -1 outside the dome footprint. */
    public static int domeY(int dx, int dz) {
        int radiusSqr = dx * dx + dz * dz;
        if (radiusSqr > DOME_RADIUS * DOME_RADIUS) {
            return -1;
        }
        double remaining = 1.0D - (double) radiusSqr / (DOME_RADIUS * DOME_RADIUS);
        return WALL_TOP + (int) Math.round(DOME_HEIGHT * remaining);
    }

    public static boolean underDome(int dx, int dz) {
        return dx * dx + dz * dz <= DOME_RADIUS * DOME_RADIUS;
    }

    /** Heights of the low edge step and the two crack steps when climbing to a higher platform. */
    public static int[] crackSteps(int lower, int higher) {
        int climb = Math.max(0, higher - lower);
        return new int[]{lower + Math.min(climb, 2), lower + Math.min(climb, 4)};
    }

    /** A 5–6 block climb also carves the top of the high edge into a landing. */
    public static boolean carveHighEdge(int lower, int higher) {
        return higher - lower >= 5;
    }

    public static long mix(long value) {
        value = (value ^ (value >>> 30)) * 0xBF58476D1CE4E5B9L;
        value = (value ^ (value >>> 27)) * 0x94D049BB133111EBL;
        return value ^ (value >>> 31);
    }

    public static float hash(long seed, int x, int z) {
        long h = mix(seed ^ x * 0x9E3779B97F4A7C15L ^ z * 0xC2B2AE3D27D4EB4FL);
        return (h & 0xFFFFFFL) / (float) 0x1000000L;
    }
}
