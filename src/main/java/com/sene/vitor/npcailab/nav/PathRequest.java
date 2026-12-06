package com.sene.vitor.npcailab.nav;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

public final class PathRequest {

    public enum Status { RUNNING, FOUND, FAILED }

    public record Path(int[] cells, List<Integer> regions, double cost, boolean usedFallback) {}

    private record Node(int cell, double f) {}

    private final WalkGrid grid;
    private final int start, goal;
    private final int maxExpansions;
    private BitSet corridor;
    private boolean fallback;
    private final Map<Integer, Double> g = new HashMap<>();
    private final Map<Integer, Integer> from = new HashMap<>();
    private final PriorityQueue<Node> open = new PriorityQueue<>((a, b) -> Double.compare(a.f, b.f));
    private int expanded, totalExpanded;
    private Status status = Status.RUNNING;
    private Path path;
    private List<Integer> roomRoute;

    public PathRequest(WalkGrid grid, int start, int goal, int maxExpansions) {
        this.grid = grid;
        this.start = start;
        this.goal = goal;
        this.maxExpansions = maxExpansions;
        if (!grid.walkable(start) || !grid.walkable(goal)) {
            status = Status.FAILED;
            return;
        }
        roomRoute = searchRooms();
        corridor = new BitSet();
        if (roomRoute == null) {
            fallback = true;
            corridor = null;
        } else {
            for (int r : roomRoute) {
                corridor.set(r);
                for (int n : grid.rooms.links(r).keySet()) corridor.set(n);
            }
        }
        reset();
    }

    public Status status() { return status; }
    public Path path() { return path; }
    public int expanded() { return totalExpanded; }
    public List<Integer> roomRoute() { return roomRoute; }

    private void reset() {
        g.clear();
        from.clear();
        open.clear();
        expanded = 0;
        g.put(start, 0.0);
        open.add(new Node(start, h(start)));
    }

    public Status step(int budget) {
        for (int i = 0; i < budget && status == Status.RUNNING; i++) {
            Node n = open.poll();
            if (n == null || expanded >= maxExpansions) {
                if (fallback) status = Status.FAILED;
                else {
                    fallback = true;
                    corridor = null;
                    reset();
                }
                continue;
            }
            double gc = g.get(n.cell);
            if (n.f > gc + h(n.cell) + 1e-9) continue;
            expanded++;
            totalExpanded++;
            if (n.cell == goal) {
                finish(gc);
                break;
            }
            for (WalkGrid.Edge e : grid.edges(n.cell)) {
                int room = grid.rooms.regionOf(e.to());
                if (corridor != null && (room < 0 || !corridor.get(room))) continue;
                double cost = gc + e.cost();
                if (cost >= g.getOrDefault(e.to(), Double.MAX_VALUE)) continue;
                g.put(e.to(), cost);
                from.put(e.to(), n.cell);
                open.add(new Node(e.to(), cost + h(e.to())));
            }
        }
        return status;
    }

    public Status run() {
        while (step(Integer.MAX_VALUE) == Status.RUNNING) ;
        return status;
    }

    private double h(int cell) {
        return Math.abs(grid.x(cell) - grid.x(goal)) + Math.abs(grid.y(cell) - grid.y(goal)) + Math.abs(grid.z(cell) - grid.z(goal));
    }

    private void finish(double cost) {
        List<Integer> cells = new ArrayList<>();
        for (Integer c = goal; c != null; c = from.get(c)) cells.add(c);
        Collections.reverse(cells);
        List<Integer> regions = new ArrayList<>();
        for (int c : cells) {
            int r = grid.rooms.regionOf(c);
            if (regions.isEmpty() || regions.get(regions.size() - 1) != r) regions.add(r);
        }
        path = new Path(cells.stream().mapToInt(Integer::intValue).toArray(), regions, cost, fallback);
        status = Status.FOUND;
    }

    private List<Integer> searchRooms() {
        RoomGraph rooms = grid.rooms;
        int a = rooms.regionOf(start), b = rooms.regionOf(goal);
        if (a < 0 || b < 0) return null;
        RoomGraph.Region target = rooms.region(b);
        Map<Integer, Double> cost = new HashMap<>(Map.of(a, 0.0));
        Map<Integer, Integer> prev = new HashMap<>();
        PriorityQueue<Node> q = new PriorityQueue<>((p, r) -> Double.compare(p.f, r.f));
        q.add(new Node(a, 0));
        while (!q.isEmpty()) {
            Node n = q.poll();
            if (n.cell == b) {
                List<Integer> route = new ArrayList<>();
                for (Integer r = b; r != null; r = prev.get(r)) route.add(r);
                Collections.reverse(route);
                return route;
            }
            for (Map.Entry<Integer, Double> l : rooms.links(n.cell).entrySet()) {
                double c = cost.get(n.cell) + l.getValue();
                if (c >= cost.getOrDefault(l.getKey(), Double.MAX_VALUE)) continue;
                cost.put(l.getKey(), c);
                prev.put(l.getKey(), n.cell);
                RoomGraph.Region r = rooms.region(l.getKey());
                q.add(new Node(l.getKey(), c + Math.sqrt(sq(r.x() - target.x()) + sq(r.y() - target.y()) + sq(r.z() - target.z()))));
            }
        }
        return null;
    }

    private static double sq(double v) { return v * v; }
}
