package com.sene.vitor.npcailab.nav;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.IntUnaryOperator;

/**
 * Splits the walk grid into rooms and the doorways between them, for room-level planning and search.
 * Regions never flood across floor bands, so two floors never merge into one room. It is built once
 * with the grid; later block changes only add cells to existing regions.
 */
public final class RoomGraph {

    static final int MIN_ROOM_CELLS = 6;
    static final int MAX_GAP_WIDTH = 3;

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

    static RoomGraph build(WalkGrid grid, IntUnaryOperator band) {
        RoomGraph graph = new RoomGraph(grid);
        boolean[] doorway = doorwayCells(grid);
        for (int cell = 0; cell < doorway.length; cell++) {
            if (grid.walkable(cell) && graph.regionOf[cell] < 0) graph.addRegion(cell, doorway, band);
        }
        for (int cell = 0; cell < doorway.length; cell++) {
            if (!grid.walkable(cell)) continue;
            for (WalkGrid.Edge e : grid.edges(cell)) graph.link(graph.regionOf[cell], graph.regionOf[e.to()]);
        }
        return graph;
    }

    private static boolean[] doorwayCells(WalkGrid grid) {
        boolean[] doorway = new boolean[grid.blocks.size()];
        for (int cell = 0; cell < doorway.length; cell++) {
            if (!grid.walkable(cell)) continue;
            int x = grid.x(cell);
            int y = grid.y(cell);
            int z = grid.z(cell);
            doorway[cell] = grid.crouchOnly(cell) || grid.hasDoor(x, y, z) || grid.hasBreakable(x, y, z) || gap(grid,
                    cell);
        }
        return doorway;
    }

    private void addRegion(int seed, boolean[] doorway, IntUnaryOperator band) {
        int id = members.size();
        int seedBand = band.applyAsInt(grid.y(seed));
        List<Integer> cells = flood(seed, id, seedBand, doorway, band);
        members.add(cells.stream().mapToInt(Integer::intValue).toArray());

        double cx = 0, cy = 0, cz = 0;
        for (int m : cells) {
            cx += grid.x(m);
            cy += grid.y(m);
            cz += grid.z(m);
        }
        int size = cells.size();
        double centerX = cx / size;
        double centerY = cy / size;
        double centerZ = cz / size;
        int middle = cells.stream()
                .min(Comparator.comparingDouble(m -> distanceSq(grid.x(m), grid.y(m), grid.z(m), centerX, centerY,
                centerZ)))
                .orElse(seed);
        boolean isDoorway = doorway[seed] || size < MIN_ROOM_CELLS;
        regions.add(new Region(id, isDoorway, seedBand, centerX, centerY, centerZ, size, middle));
        links.add(new TreeMap<>());
    }

    private List<Integer> flood(int seed, int id, int seedBand, boolean[] doorway, IntUnaryOperator band) {
        List<Integer> cells = new ArrayList<>();
        ArrayDeque<Integer> queue = new ArrayDeque<>(List.of(seed));
        regionOf[seed] = id;
        while (!queue.isEmpty()) {
            int current = queue.poll();
            cells.add(current);
            for (WalkGrid.Edge e : grid.edges(current)) {
                int next = e.to();
                boolean sameKind = doorway[next] == doorway[seed];
                boolean sameBand = band.applyAsInt(grid.y(next)) == seedBand;
                if (regionOf[next] >= 0 || !sameKind || !sameBand) continue;
                regionOf[next] = id;
                queue.add(next);
            }
        }
        return cells;
    }

    static boolean gap(WalkGrid grid, int cell) {
        int x = grid.x(cell);
        int y = grid.y(cell);
        int z = grid.z(cell);
        boolean narrowAlongX = run(grid, x, y, z, 1, 0) <= MAX_GAP_WIDTH
                && (run(grid, x, y, z - 1, 1, 0) > MAX_GAP_WIDTH || run(grid, x, y, z + 1, 1, 0) > MAX_GAP_WIDTH);
        boolean narrowAlongZ = run(grid, x, y, z, 0, 1) <= MAX_GAP_WIDTH
                && (run(grid, x - 1, y, z, 0, 1) > MAX_GAP_WIDTH || run(grid, x + 1, y, z, 0, 1) > MAX_GAP_WIDTH);
        return narrowAlongX || narrowAlongZ;
    }

    private static int run(WalkGrid grid, int x, int y, int z, int dx, int dz) {
        if (!grid.walkable(grid.cell(x, y, z))) return 0;
        int length = 1;
        for (int k = 1; length <= MAX_GAP_WIDTH && grid.walkable(grid.cell(x + dx * k, y, z + dz * k)); k++) length++;
        for (int k = 1; length <= MAX_GAP_WIDTH && grid.walkable(grid.cell(x - dx * k, y, z - dz * k)); k++) length++;
        return length;
    }

    private void link(int a, int b) {
        if (a == b || a < 0 || b < 0) return;
        Region ra = regions.get(a);
        Region rb = regions.get(b);
        double distance = Math.sqrt(distanceSq(ra.x, ra.y, ra.z, rb.x, rb.y, rb.z));
        links.get(a).merge(b, distance, Math::min);
        links.get(b).merge(a, distance, Math::min);
    }

    private static double distanceSq(double ax, double ay, double az, double bx, double by, double bz) {
        double dx = ax - bx;
        double dy = ay - by;
        double dz = az - bz;
        return dx * dx + dy * dy + dz * dz;
    }

    void adopt(int cell) {
        for (WalkGrid.Edge e : grid.edges(cell)) {
            int region = regionOf[e.to()];
            if (region >= 0) {
                regionOf[cell] = region;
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
