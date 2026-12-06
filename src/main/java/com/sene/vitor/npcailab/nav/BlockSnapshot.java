package com.sene.vitor.npcailab.nav;

import java.util.BitSet;

public final class BlockSnapshot {

    final int x0, y0, z0, nx, ny, nz;
    private final BitSet solid = new BitSet(), door = new BitSet();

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

    public void set(int x, int y, int z, boolean isSolid, boolean isDoor) {
        int i = index(x, y, z);
        if (i < 0) return;
        solid.set(i, isSolid);
        door.set(i, isDoor);
    }
}
