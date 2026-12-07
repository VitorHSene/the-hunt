package com.sene.vitor.npcailab.nav;

import java.util.BitSet;

public final class BlockSnapshot {

    final int x0, y0, z0, nx, ny, nz;
    private final BitSet solid = new BitSet(), door = new BitSet(), breakable = new BitSet();

    public BlockSnapshot(int[] box) {
        x0 = box[0];
        y0 = box[1];
        z0 = box[2];
        nx = box[3] - box[0] + 1;
        ny = box[4] - box[1] + 1;
        nz = box[5] - box[2] + 1;
    }

    public int[] box() {
        return new int[]{x0, y0, z0, x0 + nx - 1, y0 + ny - 1, z0 + nz - 1};
    }

    public boolean inside(int x, int y, int z) {
        return x >= x0 && y >= y0 && z >= z0 && x < x0 + nx && y < y0 + ny && z < z0 + nz;
    }

    int index(int x, int y, int z) {
        return inside(x, y, z) ? ((y - y0) * nz + (z - z0)) * nx + (x - x0) : -1;
    }

    int x(int i) { return i % nx + x0; }
    int y(int i) { return i / (nx * nz) + y0; }
    int z(int i) { return (i / nx) % nz + z0; }
    int size() { return nx * ny * nz; }

    public boolean solid(int x, int y, int z) {
        int i = index(x, y, z);
        return i >= 0 && solid.get(i);
    }

    public boolean door(int x, int y, int z) {
        int i = index(x, y, z);
        return i >= 0 && door.get(i);
    }

    public boolean breakable(int x, int y, int z) {
        int i = index(x, y, z);
        return i >= 0 && breakable.get(i);
    }

    public boolean clearLine(double ax, double ay, double az, double bx, double by, double bz, boolean doorsBlock) {
        double dx = bx - ax, dy = by - ay, dz = bz - az, len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        int steps = Math.max(1, (int) Math.ceil(len * 4));
        int sx = (int) Math.floor(ax), sy = (int) Math.floor(ay), sz = (int) Math.floor(az);
        int ex = (int) Math.floor(bx), ey = (int) Math.floor(by), ez = (int) Math.floor(bz);
        for (int i = 1; i < steps; i++) {
            double t = (double) i / steps;
            int x = (int) Math.floor(ax + dx * t), y = (int) Math.floor(ay + dy * t), z = (int) Math.floor(az + dz * t);
            if ((x == sx && y == sy && z == sz) || (x == ex && y == ey && z == ez)) continue;
            if (solid(x, y, z) || (doorsBlock && door(x, y, z))) return false;
        }
        return true;
    }

    public void set(int x, int y, int z, boolean isSolid, boolean isDoor) {
        set(x, y, z, isSolid, isDoor, false);
    }

    public void set(int x, int y, int z, boolean isSolid, boolean isDoor, boolean isBreakable) {
        int i = index(x, y, z);
        if (i < 0) return;
        solid.set(i, isSolid);
        door.set(i, isDoor);
        breakable.set(i, isBreakable);
    }
}
