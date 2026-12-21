package com.sene.vitor.npcailab.survival;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.zip.GZIPInputStream;

/**
 * A bitmap of the cells a player may stand in, baked offline and shipped with the map.
 * Used only to catch players who got out of bounds. Coordinates are relative to the map origin.
 */
final class NavMap {

    private final int x0, y0, z0, nx, ny, nz;
    private final byte[] bits;

    private NavMap(int x0, int y0, int z0, int nx, int ny, int nz, byte[] bits) {
        this.x0 = x0;
        this.y0 = y0;
        this.z0 = z0;
        this.nx = nx;
        this.ny = ny;
        this.nz = nz;
        this.bits = bits;
    }

    static NavMap read(InputStream gz) throws IOException {
        try (DataInputStream in = new DataInputStream(new GZIPInputStream(gz))) {
            int x0 = in.readInt(), y0 = in.readInt(), z0 = in.readInt(), nx = in.readInt(), ny = in.readInt(), nz = in.readInt();
            return new NavMap(x0, y0, z0, nx, ny, nz, in.readAllBytes());
        }
    }

    boolean has(int x, int y, int z) {
        x -= x0;
        y -= y0;
        z -= z0;
        if (x < 0 || y < 0 || z < 0 || x >= nx || y >= ny || z >= nz) return false;
        int i = (y * nz + z) * nx + x;
        return (i >> 3) < bits.length && (bits[i >> 3] >> (i & 7) & 1) != 0;
    }
}
