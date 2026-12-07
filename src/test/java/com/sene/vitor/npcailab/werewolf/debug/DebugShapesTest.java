package com.sene.vitor.npcailab.werewolf.debug;

import com.sene.vitor.npcailab.corecomponents.vision.ViewCone;
import org.joml.Matrix4d;
import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DebugShapesTest {

    private static final Vector3d EYE = new Vector3d(10, 65, -3);
    private static final double YAW = Math.toRadians(35), PITCH = Math.toRadians(-20), LENGTH = 12;

    private static ViewCone.Angles mesh(Matrix4d m, double x, double y, double z) {
        Vector3d p = m.transformPosition(new Vector3d(x, y, z)).sub(EYE);
        return ViewCone.angles(p.x, p.y, p.z, YAW, PITCH);
    }

    @Test
    void coneEdgesMatchUpAndDownAtTheRange() {
        Matrix4d m = DebugShapes.viewCone(DebugShapes.gaze(EYE, YAW, PITCH), 30, 40, 15, LENGTH);
        assertEquals(0, mesh(m, 0, 0.5, 0).distance(), 1e-9);
        ViewCone.Angles top = mesh(m, 0, -0.5, -0.5), bottom = mesh(m, 0, -0.5, 0.5);
        assertEquals(40, top.elevation(), 1e-6);
        assertEquals(0, top.azimuth(), 1e-6);
        assertEquals(-15, bottom.elevation(), 1e-6);
    }

    @Test
    void coneSidesMatchTheHorizontalHalfWidth() {
        Matrix4d m = DebugShapes.viewCone(DebugShapes.gaze(EYE, YAW, PITCH), 50, 25, 25, LENGTH);
        assertEquals(50, mesh(m, 0.5, -0.5, 0).azimuth(), 1e-6);
        assertEquals(-50, mesh(m, -0.5, -0.5, 0).azimuth(), 1e-6);
        ViewCone.Angles center = mesh(m, 0, -0.5, 0);
        assertEquals(0, center.azimuth(), 1e-6);
        assertEquals(0, center.elevation(), 1e-6);
        assertEquals(LENGTH, center.distance(), 1e-6);
    }

    @Test
    void sectorsOpenAheadFlatAndUpright() {
        Matrix4d gaze = DebugShapes.gaze(EYE, YAW, PITCH);
        ViewCone.Angles flat = mesh(DebugShapes.sectorFrame(gaze, false, 0), 0, 0, 5);
        assertEquals(0, flat.azimuth(), 1e-6);
        assertEquals(0, flat.elevation(), 1e-6);
        ViewCone.Angles side = mesh(DebugShapes.sectorFrame(gaze, false, 0), 5, 0, 0);
        assertEquals(0, side.elevation(), 1e-6);
        ViewCone.Angles upright = mesh(DebugShapes.sectorFrame(gaze, true, 10), 0, 0, 5);
        assertEquals(10, upright.elevation(), 1e-6);
        assertEquals(90, Math.abs(mesh(DebugShapes.sectorFrame(gaze, true, 0), 5, 0, 0).elevation()), 1e-6);
    }
}
