package com.sene.vitor.npcailab.survival;

import com.hypixel.hytale.protocol.BlockMaterial;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.universe.world.World;
import com.sene.vitor.npcailab.config.SensesConfig;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

/**
 * A player-sized A* over live world blocks, for the particle trail to the nearest key.
 * Kept apart from the wolf's grid because the player fits places the wolf does not. It stops at
 * maxNodes because it runs on the world thread.
 */
final class KeyGuide {

    private static final int[][] DIRS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    private KeyGuide() {}

    interface Cells {
        boolean passable(int x, int y, int z);
    }

    static Cells cells(World w, String doorGlobs) {
        return (x, y, z) -> {
            int id = MapBlocks.blockIdAt(w, x, y, z);
            if (id == 0) return true;
            if (id < 0) return false;
            BlockType t = BlockType.getAssetMap().getAsset(id);
            return t == null || t.getMaterial() == BlockMaterial.Empty || SensesConfig.matchesAny(t.getId(), doorGlobs);
        };
    }

    static boolean walkable(Cells c, int x, int y, int z) {
        return c.passable(x, y, z) && c.passable(x, y + 1, z) && !c.passable(x, y - 1, z);
    }

    private static long key(int x, int y, int z) {
        return ((long) (x + 1_000_000) * 4096 + (y + 2048)) * 2_000_000L + (z + 1_000_000);
    }

    private record Node(int x, int y, int z, double f) {}

    static List<int[]> path(Cells c, int[] start, int[] goal, int maxNodes) {
        int[] s = settle(c, start);
        if (s == null) return null;
        Map<Long, Double> g = new HashMap<>();
        Map<Long, int[]> from = new HashMap<>();
        PriorityQueue<Node> open = new PriorityQueue<>((a, b) -> Double.compare(a.f, b.f));
        g.put(key(s[0], s[1], s[2]), 0.0);
        open.add(new Node(s[0], s[1], s[2], h(s, goal)));
        int expanded = 0;
        while (!open.isEmpty() && expanded++ < maxNodes) {
            Node n = open.poll();
            int[] cur = {n.x, n.y, n.z};
            double gc = g.get(key(n.x, n.y, n.z));
            if (n.f > gc + h(cur, goal) + 1e-9) continue;
            if (Math.abs(n.x - goal[0]) + Math.abs(n.z - goal[2]) <= 1
                    && Math.abs(n.y - goal[1]) <= 1) return unwind(from, cur);
            for (int[] d : DIRS) {
                int nx = n.x + d[0], nz = n.z + d[1];
                int[] next = step(c, n.x, n.y, n.z, nx, nz);
                if (next == null) continue;
                double cost = gc + 1 + 0.5 * Math.abs(next[1] - n.y);
                long k = key(next[0], next[1], next[2]);
                if (cost >= g.getOrDefault(k, Double.MAX_VALUE)) continue;
                g.put(k, cost);
                from.put(k, cur);
                open.add(new Node(next[0], next[1], next[2], cost + h(next, goal)));
            }
        }
        return null;
    }

    private static int[] step(Cells c, int x, int y, int z, int nx, int nz) {
        if (walkable(c, nx, y, nz)) return new int[]{nx, y, nz};
        if (c.passable(x, y + 2, z) && walkable(c, nx, y + 1, nz)) return new int[]{nx, y + 1, nz};
        if (!c.passable(nx, y, nz) || !c.passable(nx, y + 1, nz)) return null;
        for (int dy = 1; dy <= 3; dy++) if (walkable(c, nx, y - dy, nz)) return new int[]{nx, y - dy, nz};
        return null;
    }

    private static int[] settle(Cells c, int[] p) {
        for (int dy : new int[]{0, 1, -1}) if (walkable(c, p[0], p[1] + dy, p[2])) return new int[]{p[0], p[1] + dy,
                p[2]};
        return null;
    }

    private static double h(int[] a, int[] b) {
        return Math.abs(a[0] - b[0]) + 1.5 * Math.abs(a[1] - b[1]) + Math.abs(a[2] - b[2]);
    }

    private static List<int[]> unwind(Map<Long, int[]> from, int[] end) {
        List<int[]> out = new ArrayList<>();
        for (int[] p = end; p != null; p = from.get(key(p[0], p[1], p[2]))) out.add(p);
        Collections.reverse(out);
        return out;
    }
}
