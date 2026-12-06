package com.sene.vitor.npcailab.corecomponents.vision;

public record ViewCone(double horizontal, double up, double down, double narrow, double range) {

    public record Angles(double azimuth, double elevation, double distance) {}

    public static Angles angles(double dx, double dy, double dz, double yaw, double pitch) {
        double sy = Math.sin(yaw), cy = Math.cos(yaw), sp = Math.sin(pitch), cp = Math.cos(pitch);
        double forward = -dx * sy - dz * cy, side = dx * cy - dz * sy;
        double ahead = forward * cp + dy * sp, above = -forward * sp + dy * cp;
        return new Angles(Math.toDegrees(Math.atan2(side, ahead)), Math.toDegrees(Math.atan2(above, Math.hypot(ahead, side))),
                Math.sqrt(dx * dx + dy * dy + dz * dz));
    }

    public double scale(double distance) {
        return range <= 0 ? 1 : 1 - narrow * Math.min(1, distance / range);
    }

    public double value(Angles a) {
        if (a.distance() < 1e-6) return 0;
        double s = scale(a.distance()), vertical = (a.elevation() >= 0 ? up : down) * s;
        if (vertical <= 0) return Double.POSITIVE_INFINITY;
        double v = a.elevation() / vertical;
        if (horizontal >= 360) return v * v;
        double half = horizontal / 2 * s;
        if (half <= 0) return Double.POSITIVE_INFINITY;
        double h = a.azimuth() / half;
        return h * h + v * v;
    }

    public boolean contains(Angles a) {
        return value(a) <= 1;
    }

    public boolean contains(double dx, double dy, double dz, double yaw, double pitch) {
        return contains(angles(dx, dy, dz, yaw, pitch));
    }

    public static double[] direction(double azimuth, double elevation, double yaw, double pitch) {
        double az = Math.toRadians(azimuth), el = Math.toRadians(elevation);
        double ahead = Math.cos(el) * Math.cos(az), side = Math.cos(el) * Math.sin(az), above = Math.sin(el);
        double sp = Math.sin(pitch), cp = Math.cos(pitch), sy = Math.sin(yaw), cy = Math.cos(yaw);
        double forward = ahead * cp - above * sp, dy = ahead * sp + above * cp;
        return new double[]{-forward * sy + side * cy, dy, -forward * cy - side * sy};
    }
}
