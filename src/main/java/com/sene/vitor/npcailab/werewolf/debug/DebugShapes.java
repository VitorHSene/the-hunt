package com.sene.vitor.npcailab.werewolf.debug;

import com.hypixel.hytale.math.matrix.Matrix4dUtil;
import com.hypixel.hytale.protocol.DebugFlags;
import com.hypixel.hytale.protocol.DebugShape;
import com.hypixel.hytale.protocol.packets.player.ClearDebugShapes;
import com.hypixel.hytale.protocol.packets.player.DisplayDebug;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import org.joml.Matrix4d;
import org.joml.Matrix4dc;
import org.joml.Vector3dc;
import org.joml.Vector3fc;

import java.util.Collection;

final class DebugShapes {

    static final int FLAG_NONE = DebugFlags.None, FLAG_FADE = DebugFlags.Fade, FLAG_NO_WIREFRAME = DebugFlags.NoWireframe, FLAG_NO_SOLID = DebugFlags.NoSolid;

    private final Collection<PlayerRef> viewers;
    int sent;

    DebugShapes(Collection<PlayerRef> viewers) {
        this.viewers = viewers;
    }

    void add(DebugShape shape, Matrix4dc matrix, Vector3fc color, float opacity, float time, int flags,
            float[] shapeParams) {
        DisplayDebug packet = new DisplayDebug(shape, Matrix4dUtil.asFloatData(matrix), color, time, (byte) flags,
                shapeParams, opacity, null);
        for (PlayerRef p : viewers) p.getPacketHandler().write(packet);
        sent++;
    }

    static void clear(Collection<PlayerRef> viewers) {
        ClearDebugShapes packet = new ClearDebugShapes();
        for (PlayerRef p : viewers) p.getPacketHandler().write(packet);
    }

    void addSphere(Vector3dc c, double radius, Vector3fc color, float opacity, float time, int flags) {
        add(DebugShape.Sphere, new Matrix4d().translate(c).scale(radius * 2), color, opacity, time, flags, null);
    }

    void addLine(Vector3dc a, Vector3dc b, Vector3fc color, float opacity, double thickness, float time, int flags) {
        double dx = b.x() - a.x(), dy = b.y() - a.y(), dz = b.z() - a.z(), length = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (length < 0.001) return;
        add(DebugShape.Cylinder, along(a, dx, dy, dz).translate(0, length / 2, 0).scale(thickness, length, thickness),
                color, opacity, time, flags, null);
    }

    void addArrow(Vector3dc from, double dx, double dy, double dz, Vector3fc color, float opacity, float time,
            int flags) {
        double length = Math.sqrt(dx * dx + dy * dy + dz * dz), shaft = length - 0.3;
        Matrix4d base = along(from, dx, dy, dz);
        if (shaft > 0) add(DebugShape.Cylinder, new Matrix4d(base).translate(0, shaft / 2, 0).scale(0.1, shaft, 0.1),
                color, opacity, time, flags, null);
        add(DebugShape.Cone, new Matrix4d(base).translate(0, shaft + 0.15, 0).scale(0.3), color, opacity, time, flags,
                null);
    }

    void addDisc(Matrix4dc matrix, double outerRadius, double innerRadius, Vector3fc color, float opacity,
            int segments, float time, int flags) {
        add(DebugShape.Disc, matrix, color, opacity, time, flags,
                new float[]{(float) outerRadius, segments, (float) innerRadius, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0});
    }

    void addSector(Matrix4dc matrix, double outerRadius, double angle, double innerRadius, Vector3fc color,
            float opacity, int segments, float time, int flags) {
        add(DebugShape.Sector, matrix, color, opacity, time, flags,
                new float[]{(float) outerRadius, (float) angle, (float) innerRadius, segments, 0, 0, 0, 0, 0, 0, 0, 0,
                0, 0, 0, 0});
    }

    static Matrix4d along(Vector3dc from, double dx, double dy, double dz) {
        return new Matrix4d().translate(from)
                .rotate(-(Math.atan2(dz, dx) + Math.PI / 2), 0, 1, 0)
                .rotate(-Math.atan2(Math.sqrt(dx * dx + dz * dz), dy), 1, 0, 0);
    }

    static Matrix4d gaze(Vector3dc eye, double yaw, double pitch) {
        return new Matrix4d().translate(eye).rotateY(yaw).rotateX(pitch);
    }

    static Matrix4d viewCone(Matrix4dc gaze, double halfHorizontal, double up, double down, double length) {
        double width = 2 * length * Math.tan(Math.toRadians(halfHorizontal));
        double height = 2 * length * Math.tan(Math.toRadians((up + down) / 2));
        return new Matrix4d(gaze).rotateX(Math.toRadians((up - down) / 2))
                .translate(0, 0, -length / 2).rotateX(Math.PI / 2).scale(width, length, height);
    }

    static Matrix4d sectorFrame(Matrix4dc gaze, boolean vertical, double tiltDegrees) {
        Matrix4d m = new Matrix4d(gaze).rotateX(Math.toRadians(tiltDegrees));
        if (vertical) m.rotateZ(Math.PI / 2);
        return m.rotateY(Math.PI);
    }
}
