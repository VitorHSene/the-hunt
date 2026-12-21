package com.sene.vitor.npcailab.nav;

import java.util.BitSet;

/**
 * A copy of the map box as solid, door and breakable bits, for the wolf's navigation and line of
 * sight.
 * Reading the copy is cheaper than the live chunk store on every check. Anything outside the box
 * counts as empty, and clearLine skips the start and end blocks so the eye and the target never block
 * their own ray.
 */
public final class BlockSnapshot {

    private static final int LINE_SAMPLES_PER_BLOCK = 4;

    private final int minX, minY, minZ;
    private final int sizeX, sizeY, sizeZ;
    private final BitSet solid = new BitSet();
    private final BitSet door = new BitSet();
    private final BitSet breakable = new BitSet();

    public BlockSnapshot(int[] box) {
        minX = box[0];
        minY = box[1];
        minZ = box[2];
        sizeX = box[3] - box[0] + 1;
        sizeY = box[4] - box[1] + 1;
        sizeZ = box[5] - box[2] + 1;
    }

    public int[] box() {
        return new int[]{minX, minY, minZ, minX + sizeX - 1, minY + sizeY - 1, minZ + sizeZ - 1};
    }

    public boolean inside(int x, int y, int z) {
        return x >= minX && y >= minY && z >= minZ && x < minX + sizeX && y < minY + sizeY && z < minZ + sizeZ;
    }

    int index(int x, int y, int z) {
        if (!inside(x, y, z)) return -1;
        int layer = y - minY;
        int row = z - minZ;
        int column = x - minX;
        return (layer * sizeZ + row) * sizeX + column;
    }

    int x(int index) { return index % sizeX + minX; }
    int y(int index) { return index / (sizeX * sizeZ) + minY; }
    int z(int index) { return (index / sizeX) % sizeZ + minZ; }
    int size() { return sizeX * sizeY * sizeZ; }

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
        double dx = bx - ax;
        double dy = by - ay;
        double dz = bz - az;
        double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
        int samples = Math.max(1, (int) Math.ceil(length * LINE_SAMPLES_PER_BLOCK));

        int startX = (int) Math.floor(ax);
        int startY = (int) Math.floor(ay);
        int startZ = (int) Math.floor(az);
        int endX = (int) Math.floor(bx);
        int endY = (int) Math.floor(by);
        int endZ = (int) Math.floor(bz);
        for (int i = 1; i < samples; i++) {
            double t = (double) i / samples;
            int x = (int) Math.floor(ax + dx * t);
            int y = (int) Math.floor(ay + dy * t);
            int z = (int) Math.floor(az + dz * t);
            boolean atStart = x == startX && y == startY && z == startZ;
            boolean atEnd = x == endX && y == endY && z == endZ;
            if (atStart || atEnd) continue;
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
