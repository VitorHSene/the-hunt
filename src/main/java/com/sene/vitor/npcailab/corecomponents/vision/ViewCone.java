package com.sene.vitor.npcailab.corecomponents.vision;

/**
 * An oval field of view in head space, with separate up and down limits, that narrows with distance.
 * Pure math with no engine types, so it is unit tested and shared with the debug draw.
 */
public record ViewCone(double horizontal, double up, double down, double narrow, double range) {

    public record Angles(double azimuth, double elevation, double distance) {}

    public static Angles angles(double dx, double dy, double dz, double yaw, double pitch) {
        double sinYaw = Math.sin(yaw);
        double cosYaw = Math.cos(yaw);
        double sinPitch = Math.sin(pitch);
        double cosPitch = Math.cos(pitch);

        double forward = -dx * sinYaw - dz * cosYaw;
        double side = dx * cosYaw - dz * sinYaw;
        double ahead = forward * cosPitch + dy * sinPitch;
        double above = -forward * sinPitch + dy * cosPitch;

        double azimuth = Math.toDegrees(Math.atan2(side, ahead));
        double elevation = Math.toDegrees(Math.atan2(above, Math.hypot(ahead, side)));
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        return new Angles(azimuth, elevation, distance);
    }

    public double scale(double distance) {
        if (range <= 0) return 1;
        return 1 - narrow * Math.min(1, distance / range);
    }

    public double value(Angles a) {
        if (a.distance() < 1e-6) return 0;
        double scale = scale(a.distance());

        double verticalHalf = (a.elevation() >= 0 ? up : down) * scale;
        if (verticalHalf <= 0) return Double.POSITIVE_INFINITY;
        double v = a.elevation() / verticalHalf;
        if (horizontal >= 360) return v * v;

        double horizontalHalf = horizontal / 2 * scale;
        if (horizontalHalf <= 0) return Double.POSITIVE_INFINITY;
        double h = a.azimuth() / horizontalHalf;
        return h * h + v * v;
    }

    public boolean contains(Angles a) {
        return value(a) <= 1;
    }

    public boolean contains(double dx, double dy, double dz, double yaw, double pitch) {
        return contains(angles(dx, dy, dz, yaw, pitch));
    }

    public static double[] direction(double azimuth, double elevation, double yaw, double pitch) {
        double az = Math.toRadians(azimuth);
        double el = Math.toRadians(elevation);
        double ahead = Math.cos(el) * Math.cos(az);
        double side = Math.cos(el) * Math.sin(az);
        double above = Math.sin(el);

        double sinPitch = Math.sin(pitch);
        double cosPitch = Math.cos(pitch);
        double sinYaw = Math.sin(yaw);
        double cosYaw = Math.cos(yaw);

        double forward = ahead * cosPitch - above * sinPitch;
        double dy = ahead * sinPitch + above * cosPitch;
        return new double[]{-forward * sinYaw + side * cosYaw, dy, -forward * cosYaw - side * sinYaw};
    }
}
