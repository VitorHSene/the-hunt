package com.sene.vitor.npcailab.nav;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

import static org.junit.jupiter.api.Assertions.*;

class WalkGridTest {

    private static final Body WOLF = new Body(1.6, 2.6, 1.6, 1, 2, 4);

    private static BlockSnapshot floor(int w, int d) {
        BlockSnapshot s = new BlockSnapshot(new int[]{0, 0, 0, w - 1, 8, d - 1});
        for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) s.set(x, 0, z, true, false);
        return s;
    }

    private static void wall(BlockSnapshot s, int x, int z0, int z1, int y0, int y1) {
        for (int z = z0; z <= z1; z++) for (int y = y0; y <= y1; y++) s.set(x, y, z, true, false);
    }

    private static WalkGrid grid(BlockSnapshot s) {
        return WalkGrid.build(s, WOLF, WalkGrid.Costs.DEFAULT, y -> 0);
    }

    private static PathRequest.Path path(WalkGrid g, int[] a, int[] b) {
        PathRequest r = new PathRequest(g, g.cell(a[0], a[1], a[2]), g.cell(b[0], b[1], b[2]), 100_000);
        return r.run() == PathRequest.Status.FOUND ? r.path() : null;
    }

    @Test
    void bodyNeedsAFullFootprintAndHeadroom() {
        BlockSnapshot s = floor(10, 10);
        s.set(5, 3, 5, true, false);
        WalkGrid g = grid(s);
        assertTrue(g.walkable(g.cell(1, 1, 1)));
        assertFalse(g.crouchOnly(g.cell(1, 1, 1)));
        assertTrue(g.crouchOnly(g.cell(4, 1, 4)), "a block 2 above the feet leaves crouch room only");
        assertFalse(g.walkable(g.cell(9, 1, 9)), "the footprint would hang out of the box");
    }

    @Test
    void cannotEnterATwoHighOneWideCrawlspaceButThePlayerCan() {
        BlockSnapshot s = floor(12, 9);
        for (int x = 0; x < 12; x++) for (int z = 0; z < 9; z++) if (z != 4) wall(s, x, z, z, 1, 3);
        for (int x = 0; x < 12; x++) s.set(x, 2, 4, true, false);
        WalkGrid g = grid(s);
        for (int x = 0; x < 11; x++) assertFalse(g.walkable(g.cell(x, 1, 4)));
        assertTrue(g.playerOnly(5, 1, 4), "player-only cell for hiding");
    }

    @Test
    void heuristicNeverOverestimatesOverAHill() {
        BlockSnapshot s = floor(20, 8);
        int[] heights = {1, 2, 3, 3, 2, 1};
        for (int i = 0; i < heights.length; i++)
            for (int z = 1; z < 8; z++) for (int y = 1; y <= heights[i]; y++) s.set(7 + i, y, z, true, false);
        WalkGrid g = grid(s);
        int start = g.cell(2, 1, 5), goal = g.cell(17, 1, 5);

        Map<Integer, List<WalkGrid.Edge>> into = new HashMap<>();
        for (int c = 0; c < s.size(); c++)
            if (g.walkable(c)) for (WalkGrid.Edge e : g.edges(c))
                into.computeIfAbsent(e.to(), k -> new ArrayList<>()).add(new WalkGrid.Edge(c, e.move(), e.cost(), e.crouch()));
        Map<Integer, Double> toGoal = new HashMap<>(Map.of(goal, 0.0));
        PriorityQueue<double[]> queue = new PriorityQueue<>(Comparator.comparingDouble(n -> n[1]));
        queue.add(new double[]{goal, 0});
        while (!queue.isEmpty()) {
            double[] n = queue.poll();
            if (n[1] > toGoal.get((int) n[0])) continue;
            for (WalkGrid.Edge e : into.getOrDefault((int) n[0], List.of())) {
                double c = n[1] + e.cost();
                if (c < toGoal.getOrDefault(e.to(), Double.MAX_VALUE)) {
                    toGoal.put(e.to(), c);
                    queue.add(new double[]{e.to(), c});
                }
            }
        }

        PathRequest r = new PathRequest(g, start, goal, 100_000);
        toGoal.forEach((cell, cost) -> assertTrue(r.heuristic(cell) <= cost + 1e-9, "overestimates at " + cell));
        assertEquals(PathRequest.Status.FOUND, r.run());
        assertEquals(toGoal.get(start), r.path().cost(), 1e-9);
    }

    @Test
    void stepsOneJumpsTwoButNotThree() {
        BlockSnapshot s = floor(14, 4);
        for (int z = 0; z < 4; z++) {
            s.set(4, 1, z, true, false);
            s.set(8, 1, z, true, false); s.set(8, 2, z, true, false);
        }
        WalkGrid g = grid(s);
        WalkGrid.Edge step = g.edges(g.cell(2, 1, 1)).stream().filter(e -> g.x(e.to()) == 3).findFirst().orElseThrow();
        assertEquals(WalkGrid.Move.STEP, step.move());
        assertEquals(2, g.y(step.to()));
        WalkGrid.Edge jump = g.edges(g.cell(6, 1, 1)).stream().filter(e -> g.x(e.to()) == 7).findFirst().orElseThrow();
        assertEquals(WalkGrid.Move.JUMP, jump.move());
        assertEquals(3, g.y(jump.to()));

        BlockSnapshot t = floor(10, 4);
        for (int z = 0; z < 4; z++) for (int y = 1; y <= 3; y++) t.set(5, y, z, true, false);
        WalkGrid h = grid(t);
        assertTrue(h.edges(h.cell(3, 1, 1)).stream().noneMatch(e -> h.x(e.to()) == 4), "3 high is a wall");
    }

    private static WalkGrid ledge(int depth) {
        BlockSnapshot s = new BlockSnapshot(new int[]{0, -8, 0, 7, 8, 3});
        for (int z = 0; z < 4; z++) {
            for (int x = 0; x < 4; x++) s.set(x, 0, z, true, false);
            for (int x = 4; x < 8; x++) s.set(x, -depth, z, true, false);
        }
        return grid(s);
    }

    @Test
    void dropsUpToTheLimitOnly() {
        WalkGrid g = ledge(4);
        WalkGrid.Edge drop = g.edges(g.cell(3, 1, 1)).stream().filter(e -> g.x(e.to()) == 4).findFirst().orElseThrow();
        assertEquals(WalkGrid.Move.DROP, drop.move());
        assertEquals(-3, g.y(drop.to()));
        WalkGrid h = ledge(5);
        assertTrue(h.edges(h.cell(3, 1, 1)).stream().noneMatch(e -> h.x(e.to()) == 4), "5 down is too far");
    }

    @Test
    void doorsArePassableButCostMore() {
        BlockSnapshot s = floor(12, 6);
        wall(s, 6, 0, 5, 1, 8);
        for (int z = 2; z <= 3; z++) for (int y = 1; y <= 2; y++) s.set(6, y, z, false, true);
        for (int z = 2; z <= 3; z++) s.set(6, 3, z, false, false);
        WalkGrid g = grid(s);
        PathRequest.Path p = path(g, new int[]{1, 1, 2}, new int[]{9, 1, 2});
        assertNotNull(p);
        boolean crossedDoor = false;
        for (int i = 0; i + 1 < p.cells().length; i++) {
            int a = p.cells()[i], b = p.cells()[i + 1];
            crossedDoor |= g.edges(a).stream().anyMatch(e -> e.to() == b && e.move() == WalkGrid.Move.DOOR);
        }
        assertTrue(crossedDoor);
        assertTrue(p.cost() > p.cells().length - 1, "door moves cost extra");
    }

    @Test
    void roomGraphRoutesThroughTheDoorwayBetweenRooms() {
        BlockSnapshot s = floor(20, 6);
        for (int wx : new int[]{6, 13}) {
            wall(s, wx, 0, 5, 1, 8);
            for (int z = 2; z <= 3; z++) for (int y = 1; y <= 2; y++) s.set(wx, y, z, false, true);
            for (int z = 2; z <= 3; z++) s.set(wx, 3, z, false, false);
        }
        WalkGrid g = grid(s);
        RoomGraph r = g.rooms();
        int a = r.regionOf(g.cell(1, 1, 1)), b = r.regionOf(g.cell(9, 1, 1)), c = r.regionOf(g.cell(17, 1, 1));
        assertTrue(a != b && b != c && a != c, "three rooms: " + a + " " + b + " " + c);
        assertEquals(3, r.roomCount());
        PathRequest req = new PathRequest(g, g.cell(1, 1, 1), g.cell(17, 1, 1), 100_000);
        assertEquals(PathRequest.Status.FOUND, req.run());
        assertEquals(a, req.roomRoute().get(0));
        assertEquals(c, req.roomRoute().get(req.roomRoute().size() - 1));
        assertTrue(req.roomRoute().contains(b), "the middle room is on the route: " + req.roomRoute());
        assertFalse(req.path().usedFallback());
        assertTrue(req.path().regions().containsAll(java.util.List.of(a, b, c)));
    }

    @Test
    void anOpenGapInAWallSplitsRoomsButACorridorStaysOneArea() {
        BlockSnapshot s = floor(24, 12);
        wall(s, 8, 0, 11, 1, 8);
        for (int z = 5; z <= 6; z++) for (int y = 1; y <= 3; y++) s.set(8, y, z, false, false);
        for (int x = 9; x < 24; x++) { wall(s, x, 0, 3, 1, 8); wall(s, x, 7, 11, 1, 8); }
        WalkGrid g = WalkGrid.build(s, new Body(0.6, 1.9, 1.6, 1, 4, 16), WalkGrid.Costs.DEFAULT, y -> 0);
        RoomGraph r = g.rooms();
        int room = r.regionOf(g.cell(2, 1, 2)), door = r.regionOf(g.cell(8, 1, 5)), corridor = r.regionOf(g.cell(15, 1, 5));
        assertTrue(r.region(door).doorway(), "the 2-wide gap is a doorway");
        assertNotEquals(room, corridor);
        assertFalse(r.region(corridor).doorway(), "a 3-wide corridor is an area of its own");
        assertEquals(corridor, r.regionOf(g.cell(22, 1, 4)));
    }

    @Test
    void aStepUnderALowCeilingIsLeftOut() {
        BlockSnapshot s = floor(10, 4);
        for (int z = 0; z < 4; z++) {
            s.set(5, 1, z, true, false);
            for (int x = 0; x < 5; x++) s.set(x, 4, z, true, false);
        }
        WalkGrid g = grid(s);
        assertNull(g.edge(g.cell(3, 1, 1), g.cell(4, 2, 1)), "standing, the head hits the ceiling on the way up");
        WalkGrid.Edge flat = g.edge(g.cell(1, 1, 1), g.cell(2, 1, 1));
        assertFalse(flat.crouch());
    }

    @Test
    void reachNeedsACellInTheSamePieceWithinReach() {
        BlockSnapshot s = floor(12, 6);
        wall(s, 6, 0, 5, 1, 8);
        WalkGrid g = grid(s);
        int from = g.cell(1, 1, 1);
        assertTrue(g.approach(4.5, 1, 2.5, 2.5, from) >= 0, "same side of the wall");
        assertEquals(-1, g.approach(9.5, 1, 2.5, 2.5, from), "the other side is a different piece");
        assertTrue(g.approach(9.5, 1, 2.5, 2.5, -1) >= 0, "from anywhere it is fine");
        assertNotEquals(g.component(g.cell(1, 1, 1)), g.component(g.cell(9, 1, 1)));
    }

    @Test
    void searchRunsInSlices() {
        BlockSnapshot s = floor(40, 40);
        WalkGrid g = grid(s);
        PathRequest r = new PathRequest(g, g.cell(0, 1, 0), g.cell(37, 1, 37), 100_000);
        int ticks = 0;
        while (r.step(10) == PathRequest.Status.RUNNING) ticks++;
        assertEquals(PathRequest.Status.FOUND, r.status());
        assertTrue(ticks > 3, "took " + ticks + " slices of 10");
        assertEquals(75, r.path().cells().length);
    }

    @Test
    void placedBlocksCloseTheWayAndRemovingThemReopensIt() {
        BlockSnapshot s = floor(12, 6);
        wall(s, 6, 0, 5, 1, 8);
        for (int z = 2; z <= 3; z++) for (int y = 1; y <= 3; y++) s.set(6, y, z, false, false);
        WalkGrid g = grid(s);
        assertNotNull(path(g, new int[]{1, 1, 2}, new int[]{9, 1, 2}));
        g.setBlock(6, 1, 2, true, false);
        g.setBlock(6, 2, 2, true, false);
        assertNull(path(g, new int[]{1, 1, 2}, new int[]{9, 1, 2}), "a 2 high wardrobe in the gap");
        g.setBlock(6, 1, 2, false, false);
        g.setBlock(6, 2, 2, false, false);
        assertNotNull(path(g, new int[]{1, 1, 2}, new int[]{9, 1, 2}));
    }
}
