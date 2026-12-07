package com.sene.vitor.npcailab.nav;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.IntUnaryOperator;

public final class RoomGraph {

    static final int MIN_ROOM = 6;
    static final int GAP = 3;

    public record Region(int id, boolean doorway, int band, double x, double y, double z, int cells, int cell) {}

    private final WalkGrid grid;
    private final int[] regionOf;
    private final List<Region> regions = new ArrayList<>();
    private final List<Map<Integer, Double>> links = new ArrayList<>();
    private final List<int[]> members = new ArrayList<>();

    private RoomGraph(WalkGrid grid) {
        this.grid = grid;
        this.regionOf = new int[grid.blocks.size()];
        Arrays.fill(regionOf, -1);
    }

    static RoomGraph build(WalkGrid g, IntUnaryOperator band) {
        RoomGraph r = new RoomGraph(g);
        int n = g.blocks.size();
        boolean[] doorish = new boolean[n];
        for (int c = 0; c < n; c++) if (g.walkable(c)) doorish[c] = g.crouchOnly(c) || g.hasDoor(g.x(c), g.y(c), g.z(c)) || g.hasBreakable(g.x(c), g.y(c), g.z(c)) || gap(g, c);
        for (int c = 0; c < n; c++) {
            if (!g.walkable(c) || r.regionOf[c] >= 0) continue;
            int id = r.members.size(), b = band.applyAsInt(g.y(c));
            ArrayDeque<Integer> q = new ArrayDeque<>(List.of(c));
            List<Integer> list = new ArrayList<>();
            r.regionOf[c] = id;
            while (!q.isEmpty()) {
                int cur = q.poll();
                list.add(cur);
                for (WalkGrid.Edge e : g.edges(cur)) {
                    int t = e.to();
                    if (r.regionOf[t] >= 0 || doorish[t] != doorish[c] || band.applyAsInt(g.y(t)) != b) continue;
                    r.regionOf[t] = id;
                    q.add(t);
                }
            }
            r.members.add(list.stream().mapToInt(Integer::intValue).toArray());
            double sx = 0, sy = 0, sz = 0;
            for (int m : list) { sx += g.x(m); sy += g.y(m); sz += g.z(m); }
            int size = list.size();
            double cx = sx / size, cy = sy / size, cz = sz / size;
            int middle = list.stream().min(java.util.Comparator.comparingDouble(m -> sq(g.x(m) - cx) + sq(g.y(m) - cy) + sq(g.z(m) - cz))).orElse(c);
            r.regions.add(new Region(id, doorish[c] || size < MIN_ROOM, b, cx, cy, cz, size, middle));
            r.links.add(new TreeMap<>());
        }
        for (int c = 0; c < n; c++) {
            if (!g.walkable(c)) continue;
            for (WalkGrid.Edge e : g.edges(c)) r.link(r.regionOf[c], r.regionOf[e.to()]);
        }
        return r;
    }

    static boolean gap(WalkGrid g, int c) {
        int x = g.x(c), y = g.y(c), z = g.z(c);
        return run(g, x, y, z, 1, 0) <= GAP && (run(g, x, y, z - 1, 1, 0) > GAP || run(g, x, y, z + 1, 1, 0) > GAP)
                || run(g, x, y, z, 0, 1) <= GAP && (run(g, x - 1, y, z, 0, 1) > GAP || run(g, x + 1, y, z, 0, 1) > GAP);
    }

    private static int run(WalkGrid g, int x, int y, int z, int dx, int dz) {
        if (!g.walkable(g.cell(x, y, z))) return 0;
        int n = 1;
        for (int k = 1; n <= GAP && g.walkable(g.cell(x + dx * k, y, z + dz * k)); k++) n++;
        for (int k = 1; n <= GAP && g.walkable(g.cell(x - dx * k, y, z - dz * k)); k++) n++;
        return n;
    }

    private void link(int a, int b) {
        if (a == b || a < 0 || b < 0) return;
        Region ra = regions.get(a), rb = regions.get(b);
        double d = Math.sqrt(sq(ra.x - rb.x) + sq(ra.y - rb.y) + sq(ra.z - rb.z));
        links.get(a).merge(b, d, Math::min);
        links.get(b).merge(a, d, Math::min);
    }

    private static double sq(double v) { return v * v; }

    void adopt(int cell) {
        for (WalkGrid.Edge e : grid.edges(cell)) {
            int r = regionOf[e.to()];
            if (r >= 0) {
                regionOf[cell] = r;
                return;
            }
        }
    }

    public int regionOf(int cell) {
        return cell < 0 ? -1 : regionOf[cell];
    }

    public Region region(int id) {
        return regions.get(id);
    }

    public int[] cells(int region) {
        return members.get(region);
    }

    public int size() {
        return regions.size();
    }

    public int roomCount() {
        return (int) regions.stream().filter(r -> !r.doorway()).count();
    }

    public Map<Integer, Double> links(int region) {
        return links.get(region);
    }

    public long linkCount() {
        return links.stream().mapToLong(Map::size).sum() / 2;
    }
}
