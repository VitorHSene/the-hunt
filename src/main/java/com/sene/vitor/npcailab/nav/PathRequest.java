package com.sene.vitor.npcailab.nav;

import com.sene.vitor.npcailab.Perf;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

/**
 * One A* path search for the wolf that can be spread over several ticks with step(budget).
 * It first routes through the room graph, then searches cells only in those rooms and their
 * neighbours, and retries once without the room limit before failing. The heuristic charges the
 * cheapest climb per block, so it never overestimates.
 */
public final class PathRequest {

    public enum Status { RUNNING, FOUND, FAILED }

    public record Path(int[] cells, List<Integer> regions, double cost, boolean usedFallback) {}

    private record Node(int cell, double estimate) {}

    private static final double STALE_EPSILON = 1e-9;

    private final WalkGrid grid;
    private final int start;
    private final int goal;
    private final int maxExpansions;
    private final double climbCost;
    private BitSet corridor;
    private boolean fallback;
    private final Map<Integer, Double> costSoFar = new HashMap<>();
    private final Map<Integer, Integer> cameFrom = new HashMap<>();
    private final PriorityQueue<Node> open = new PriorityQueue<>(Comparator.comparingDouble(Node::estimate));
    private int expanded;
    private int totalExpanded;
    private Status status = Status.RUNNING;
    private Path path;
    private List<Integer> roomRoute;

    public PathRequest(WalkGrid grid, int start, int goal, int maxExpansions) {
        this.grid = grid;
        this.start = start;
        this.goal = goal;
        this.maxExpansions = maxExpansions;
        this.climbCost = Math.min(grid.costs.step() / Math.max(1, grid.body.maxStep()),
                Math.min(grid.costs.jumpPerBlock(), grid.costs.dropPerBlock()));
        if (!grid.walkable(start) || !grid.walkable(goal)) {
            status = Status.FAILED;
            return;
        }
        roomRoute = searchRooms();
        if (roomRoute == null) fallback = true;
        else corridor = corridorAround(roomRoute);
        reset();
    }

    public Status status() { return status; }
    public Path path() { return path; }
    public int expanded() { return totalExpanded; }
    public List<Integer> roomRoute() { return roomRoute; }

    private BitSet corridorAround(List<Integer> route) {
        BitSet allowed = new BitSet();
        for (int region : route) {
            allowed.set(region);
            for (int neighbour : grid.rooms.links(region).keySet()) allowed.set(neighbour);
        }
        return allowed;
    }

    private void reset() {
        costSoFar.clear();
        cameFrom.clear();
        open.clear();
        expanded = 0;
        costSoFar.put(start, 0.0);
        open.add(new Node(start, heuristic(start)));
    }

    public Status step(int budget) {
        long started = Perf.start();
        Status result = search(budget);
        Perf.stop("WolfRoute.path", started);
        return result;
    }

    private Status search(int budget) {
        for (int i = 0; i < budget && status == Status.RUNNING; i++) {
            Node node = open.poll();
            if (node == null || expanded >= maxExpansions) {
                giveUpOnCorridor();
                continue;
            }
            double cost = costSoFar.get(node.cell);
            boolean stale = node.estimate > cost + heuristic(node.cell) + STALE_EPSILON;
            if (stale) continue;
            expanded++;
            totalExpanded++;
            if (node.cell == goal) {
                finish(cost);
                break;
            }
            expand(node.cell, cost);
        }
        return status;
    }

    private void giveUpOnCorridor() {
        if (fallback) {
            status = Status.FAILED;
            return;
        }
        fallback = true;
        corridor = null;
        reset();
    }

    private void expand(int cell, double cost) {
        for (WalkGrid.Edge e : grid.edges(cell)) {
            int region = grid.rooms.regionOf(e.to());
            if (corridor != null && (region < 0 || !corridor.get(region))) continue;
            double next = cost + e.cost();
            if (next >= costSoFar.getOrDefault(e.to(), Double.MAX_VALUE)) continue;
            costSoFar.put(e.to(), next);
            cameFrom.put(e.to(), cell);
            open.add(new Node(e.to(), next + heuristic(e.to())));
        }
    }

    public Status run() {
        while (step(Integer.MAX_VALUE) == Status.RUNNING) ;
        return status;
    }

    double heuristic(int cell) {
        int dx = Math.abs(grid.x(cell) - grid.x(goal));
        int dy = Math.abs(grid.y(cell) - grid.y(goal));
        int dz = Math.abs(grid.z(cell) - grid.z(goal));
        return dx + dz + climbCost * dy;
    }

    private void finish(double cost) {
        List<Integer> cells = new ArrayList<>();
        for (Integer c = goal; c != null; c = cameFrom.get(c)) cells.add(c);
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
        int startRegion = rooms.regionOf(start);
        int goalRegion = rooms.regionOf(goal);
        if (startRegion < 0 || goalRegion < 0) return null;
        RoomGraph.Region target = rooms.region(goalRegion);

        Map<Integer, Double> cost = new HashMap<>(Map.of(startRegion, 0.0));
        Map<Integer, Integer> previous = new HashMap<>();
        PriorityQueue<Node> queue = new PriorityQueue<>(Comparator.comparingDouble(Node::estimate));
        queue.add(new Node(startRegion, 0));
        while (!queue.isEmpty()) {
            Node node = queue.poll();
            if (node.cell == goalRegion) return route(previous, goalRegion);
            for (Map.Entry<Integer, Double> link : rooms.links(node.cell).entrySet()) {
                int next = link.getKey();
                double nextCost = cost.get(node.cell) + link.getValue();
                if (nextCost >= cost.getOrDefault(next, Double.MAX_VALUE)) continue;
                cost.put(next, nextCost);
                previous.put(next, node.cell);
                queue.add(new Node(next, nextCost + straightLine(rooms.region(next), target)));
            }
        }
        return null;
    }

    private static List<Integer> route(Map<Integer, Integer> previous, int goalRegion) {
        List<Integer> route = new ArrayList<>();
        for (Integer r = goalRegion; r != null; r = previous.get(r)) route.add(r);
        Collections.reverse(route);
        return route;
    }

    private static double straightLine(RoomGraph.Region a, RoomGraph.Region b) {
        double dx = a.x() - b.x();
        double dy = a.y() - b.y();
        double dz = a.z() - b.z();
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }
}
