package io.madoka.magic.entity;

import net.minecraft.world.phys.Vec3;

/** Shared stage coordinates and timing. Axis order follows the numerals on the four bridges. */
public final class OvationPattern {
    public enum Beat { CALL, WAVES, PHOTO, FOLLOW, LOCK, BOW, CHANGE }

    public static final int RADIUS = 18;
    public static final double EDGE = RADIUS + 0.5;
    public static final int CALLER_RADIUS = 12;
    public static final int ANCHOR = 9;
    public static final Vec3 CHEST = new Vec3(0, 2.65, 1.52);
    public static final int SPOT = 3;
    public static final double HALF_WIDTH = 2.5;
    public static final int CALL = 48, CHANGE = 60, FOLLOW = 36, LOCK = 20, PHOTO = 32;
    public static final int STEAL = 80, PREVIEW = 16;
    public static final double HALF_GAP = Math.toRadians(16);
    public static final double BAND = 0.75;
    private static final int[] LAUNCH = {0, 22, 44, 66, 88, 120};
    public static final int LAST = LAUNCH.length - 1;
    public static final int WAVES = LAUNCH[LAST] + RADIUS + 1;

    private OvationPattern() {}

    public static Vec3 axis(int i) {
        return switch (i & 3) {
            case 0 -> new Vec3(0, 0, -1);
            case 1 -> new Vec3(1, 0, 0);
            case 2 -> new Vec3(0, 0, 1);
            default -> new Vec3(-1, 0, 0);
        };
    }

    public static int lights(int cheer) {
        return Math.min(3, cheer / 5);
    }

    public static double gap(int round) {
        return Math.PI * ((round & 1) == 0 ? 0.25 : 0.75);
    }

    public static boolean inGap(double x, double z, int round) {
        if (x*x + z*z < SPOT*SPOT) return false;
        double axis = gap(round);
        return Math.abs(x * Math.cos(axis) + z * Math.sin(axis)) >= Math.hypot(x,z) * Math.cos(HALF_GAP);
    }

    public static int waveAt(double age) {
        for (int i = LAST; i >= 0; --i) {
            if (age >= LAUNCH[i]) return age < LAUNCH[i] + RADIUS + 1 ? i : -1;
        }
        return -1;
    }

    public static double radius(int wave, double age) {
        double travel = Math.min(RADIUS, age - LAUNCH[wave]);
        return wave == LAST ? RADIUS - travel : travel;
    }

    public static boolean returning(double age) {
        return age >= LAUNCH[LAST] - PREVIEW;
    }

    public static boolean onBridge(double x, double z, int i) {
        Vec3 axis = axis(i);
        double along = x * axis.x + z * axis.z;
        return along >= 0 && along <= RADIUS && Math.abs(x * axis.z - z * axis.x) <= HALF_WIDTH;
    }

    public static boolean inPhoto(double x, double z, int round, int lamps) {
        if (lamps == 0) return false;
        if (x*x + z*z <= SPOT*SPOT) return true;
        for (int i = 0; i < lamps; i++) if (onBridge(x,z,round+i)) return true;
        return false;
    }

    public static double distanceSq(Vec3 a, Vec3 b) {
        double x = a.x - b.x, z = a.z - b.z;
        return x*x + z*z;
    }

    /** Intersect the actual movement segment with a finite tether, never its extension. */
    public static boolean crosses(Vec3 from, Vec3 to, Vec3 handle, Vec3 end) {
        if (from == null || distanceSq(from,to) > 4.0) return false;
        double ax = end.x - handle.x, az = end.z - handle.z;
        double before = ax*(from.z-handle.z) - az*(from.x-handle.x);
        double after = ax*(to.z-handle.z) - az*(to.x-handle.x);
        if (Math.abs(before) < 1e-6 || before*after > 0) return false;
        double fraction = before/(before-after);
        double dot = (from.x-handle.x + (to.x-from.x)*fraction)*ax
                + (from.z-handle.z + (to.z-from.z)*fraction)*az;
        return dot > 0 && dot < ax*ax + az*az;
    }
}
