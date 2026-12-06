package com.sene.vitor.npcailab.corecomponents.vision;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ViewConeTest {

    private static final ViewCone MAIN = new ViewCone(100, 40, 55, 0, 24);
    private static final double R = Math.toRadians(1);

    private static boolean seesAtElevation(ViewCone c, double elevation, double pitchDegrees) {
        return c.contains(0, 10 * Math.tan(Math.toRadians(elevation)), -10, 0, pitchDegrees * R);
    }

    @Test
    void aheadIsInside() {
        ViewCone.Angles a = ViewCone.angles(0, 0, -10, 0, 0);
        assertEquals(0, a.azimuth(), 1e-9);
        assertEquals(0, a.elevation(), 1e-9);
        assertTrue(MAIN.contains(a));
    }

    @Test
    void upAndDownLimitsAreSeparate() {
        assertTrue(seesAtElevation(MAIN, 39, 0));
        assertFalse(seesAtElevation(MAIN, 41, 0));
        assertTrue(seesAtElevation(MAIN, -54, 0));
        assertFalse(seesAtElevation(MAIN, -56, 0));
    }

    @Test
    void sidesFollowTheHeadYaw() {
        assertEquals(0, ViewCone.angles(-10, 0, 0, 90 * R, 0).azimuth(), 1e-9);
        assertTrue(MAIN.contains(10 * Math.sin(Math.toRadians(-49)), 0, -10 * Math.cos(Math.toRadians(49)), 0, 0));
        assertFalse(MAIN.contains(10 * Math.sin(Math.toRadians(51)), 0, -10 * Math.cos(Math.toRadians(51)), 0, 0));
    }

    @Test
    void ellipseCutsTheCorners() {
        double az = 0.8 * 50, el = 0.8 * 40;
        double[] d = ViewCone.direction(az, el, 0, 0);
        assertFalse(MAIN.contains(d[0] * 10, d[1] * 10, d[2] * 10, 0, 0));
        d = ViewCone.direction(0.6 * 50, 0.6 * 40, 0, 0);
        assertTrue(MAIN.contains(d[0] * 10, d[1] * 10, d[2] * 10, 0, 0));
    }

    @Test
    void behindIsOutsideExceptAllAround() {
        ViewCone peripheral = new ViewCone(200, 60, 75, 0, 14), close = new ViewCone(360, 90, 90, 0, 2.5);
        assertEquals(180, Math.abs(ViewCone.angles(0, 0, 10, 0, 0).azimuth()), 1e-9);
        assertFalse(peripheral.contains(0, 0, 2, 0, 0));
        assertTrue(close.contains(0, 0, 2, 0, 0));
        assertTrue(close.contains(0, 2, 0.01, 0, 0));
        assertTrue(close.contains(0, -2, 0.01, 0, 0));
    }

    @Test
    void pitchMovesTheEllipse() {
        assertFalse(seesAtElevation(MAIN, 60, 0));
        assertTrue(seesAtElevation(MAIN, 60, 45));
        assertFalse(seesAtElevation(MAIN, -60, 0));
        assertTrue(seesAtElevation(MAIN, -60, -30));
        assertFalse(seesAtElevation(MAIN, -20, 45));
    }

    @Test
    void narrowsWithDistance() {
        ViewCone c = new ViewCone(100, 40, 55, 0.5, 20);
        assertEquals(1, c.scale(0), 1e-9);
        assertEquals(0.5, c.scale(20), 1e-9);
        assertEquals(0.5, c.scale(40), 1e-9);
        double[] d = ViewCone.direction(40, 0, 0, 0);
        assertTrue(c.contains(d[0] * 2, d[1] * 2, d[2] * 2, 0, 0));
        assertFalse(c.contains(d[0] * 18, d[1] * 18, d[2] * 18, 0, 0));
    }

    @Test
    void directionInvertsAngles() {
        double yaw = 37 * R, pitch = -22 * R;
        double[] d = ViewCone.direction(63, -18, yaw, pitch);
        ViewCone.Angles a = ViewCone.angles(d[0], d[1], d[2], yaw, pitch);
        assertArrayEquals(new double[]{63, -18, 1}, new double[]{a.azimuth(), a.elevation(), a.distance()}, 1e-9);
    }
}
