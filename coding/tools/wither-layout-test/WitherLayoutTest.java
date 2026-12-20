import io.madoka.magic.dimension.WitherSceneLayout;

/** Plain-Java checks for the deterministic layout math; run manually with javac/java. */
public final class WitherLayoutTest {
    private WitherLayoutTest() {}

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    public static void main(String[] args) {
        check(WitherSceneLayout.routeX(-96) == 0, "route starts at x=0");
        check(WitherSceneLayout.routeX(-27) == 0, "route ends at x=0");
        check(WitherSceneLayout.routeX(-60) != 0, "route midpoint bulges away from x=0");

        check(WitherSceneLayout.routeY(-90) == 12, "route starts at spawn height");
        check(WitherSceneLayout.routeY(-84) == 11, "route descends one step");
        check(WitherSceneLayout.routeY(-78) == 10, "route reaches arena height");
        check(WitherSceneLayout.routeY(-40) == 10, "route stays at arena height");

        check(WitherSceneLayout.inRouteCorridor(WitherSceneLayout.routeX(-60), -60), "route center is inside the corridor");
        check(!WitherSceneLayout.inRouteCorridor(WitherSceneLayout.routeX(-60) + 5, -60), "outside the route is not the corridor");
        check(WitherSceneLayout.inSpawnArea(0, -96), "spawn center");
        check(!WitherSceneLayout.inSpawnArea(8, -96), "outside the spawn platform");

        check(WitherSceneLayout.inArena(0, 0), "arena center");
        check(WitherSceneLayout.inArena(19, 0), "inside arena radius");
        check(!WitherSceneLayout.inArena(21, 0), "outside arena radius");
        check(WitherSceneLayout.inApron(24, 0), "apron ring");
        check(!WitherSceneLayout.inApron(0, 0), "arena center is not apron");

        long seed = 12345L;
        int height = WitherSceneLayout.plateauHeight(seed, 3, -4);
        check(height == WitherSceneLayout.plateauHeight(seed, 3, -4), "plateau height is deterministic");
        check(height >= 7 && height <= 13, "plateau height stays in 7..13");
        for (long probe = 0L; probe < 64L; probe++) {
            int min = Integer.MAX_VALUE;
            int max = Integer.MIN_VALUE;
            int differing = 0;
            int pairs = 0;
            for (int gx = -4; gx < 4; gx++) {
                for (int gz = -9; gz < 2; gz++) {
                    int h = WitherSceneLayout.plateauHeight(probe, gx, gz);
                    int east = WitherSceneLayout.plateauHeight(probe, gx + 1, gz);
                    int south = WitherSceneLayout.plateauHeight(probe, gx, gz + 1);
                    check(h >= 7 && h <= 13, "plateau height 7..13");
                    if (h != east) {
                        differing++;
                    }
                    pairs++;
                    if (h != south) {
                        differing++;
                    }
                    pairs++;
                    min = Math.min(min, h);
                    max = Math.max(max, h);
                }
            }
            check(max - min >= 4, "plateau field has visible height variation (" + min + ".." + max + ")");
            check(differing * 2 >= pairs, "most adjacent platforms differ in height");
        }

        check(WitherSceneLayout.domeY(0, 0) == WitherSceneLayout.DOME_TOP, "dome apex");
        check(WitherSceneLayout.domeY(WitherSceneLayout.DOME_RADIUS, 0) == WitherSceneLayout.WALL_TOP,
                "dome rim meets the wall top");
        for (int dx = -WitherSceneLayout.DOME_RADIUS; dx <= WitherSceneLayout.DOME_RADIUS; dx++) {
            for (int dz = -WitherSceneLayout.DOME_RADIUS; dz <= WitherSceneLayout.DOME_RADIUS; dz++) {
                int y = WitherSceneLayout.domeY(dx, dz);
                if (WitherSceneLayout.underDome(dx, dz)) {
                    check(y >= WitherSceneLayout.WALL_TOP, "dome covers every column");
                } else {
                    check(y < 0, "dome has no shell outside its radius");
                }
            }
        }
        for (int dx = -3; dx <= 3; dx++) {
            int y = WitherSceneLayout.domeY(dx, -21);
            check(y >= 0 && y - (WitherSceneLayout.ARENA_Y + 1) <= 3,
                    "dome leaves a player-height doorway over the north gap");
        }

        for (int lower = 7; lower <= 13; lower++) {
            for (int higher = lower + 2; higher <= 13; higher++) {
                int[] steps = WitherSceneLayout.crackSteps(lower, higher);
                int carved = WitherSceneLayout.carveHighEdge(lower, higher) ? higher - 1 : higher;
                int[] climb = {lower, lower + 1, steps[0], steps[1], carved, higher};
                for (int i = 0; i + 1 < climb.length; i++) {
                    check(climb[i + 1] >= climb[i], "crack stairs never descend");
                    check(climb[i + 1] - climb[i] <= 2, "crack stairs climb at most two blocks");
                }
            }
        }

        check(WitherSceneLayout.roseExcluded(WitherSceneLayout.routeX(-60), -60), "route is excluded from roses");
        check(WitherSceneLayout.roseExcluded(0, -96), "spawn platform is excluded from roses");
        check(!WitherSceneLayout.roseExcluded(0, 0), "arena center is not excluded from roses");
        check(WitherSceneLayout.wallGap(0, -20), "north gap");
        check(!WitherSceneLayout.wallGap(0, 20), "south wall");

        check(WitherSceneLayout.rescueKind(-96) == WitherSceneLayout.RESCUE_SPAWN, "rescue spawn");
        check(WitherSceneLayout.rescueKind(-60) == WitherSceneLayout.RESCUE_ROUTE, "rescue route");
        check(WitherSceneLayout.rescueKind(-24) == WitherSceneLayout.RESCUE_ARENA, "rescue arena");
        check(WitherSceneLayout.rescueRouteZ(-120) == WitherSceneLayout.ROUTE_START, "rescue clamps north");
        check(WitherSceneLayout.rescueRouteZ(-60) == -60, "rescue keeps route z");
        check(WitherSceneLayout.rescueRouteZ(0) == WitherSceneLayout.ROUTE_END, "rescue clamps south");

        System.out.println("WitherLayoutTest: all checks passed");
    }
}
