package com.sene.vitor.npcailab.nav;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.function.IntUnaryOperator;

public final class WalkGrid {

    public enum Move { WALK, STEP, JUMP, DROP, DOOR, BREAK }

    public record Edge(int to, Move move, double cost, boolean crouch) {}

    public record Costs(double step, double jumpPerBlock, double dropPerBlock, double door, double crouch, double breakBlock) {
        public static final Costs DEFAULT = new Costs(0.5, 1, 0.5, 4, 1, 12);
    }

    private static final int[][] DIRS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    final BlockSnapshot blocks;
    final Body body;
    final Costs costs;
    private final BitSet stand = new BitSet(), crouch = new BitSet();
    RoomGraph rooms;

    private WalkGrid(BlockSnapshot blocks, Body body, Costs costs) {
        this.blocks = blocks;
        this.body = body;
        this.costs = costs;
    }

    public static WalkGrid build(BlockSnapshot blocks, Body body, Costs costs, IntUnaryOperator band) {
        WalkGrid g = new WalkGrid(blocks, body, costs);
        for (int i = 0; i < blocks.size(); i++) g.refit(i);
        g.rooms = RoomGraph.build(g, band);
        return g;
    }


    public BlockSnapshot blocks() { return blocks; }
    public Body body() { return body; }
    public RoomGraph rooms() { return rooms; }

    public int cell(int x, int y, int z) { return blocks.index(x, y, z); }
    public int x(int cell) { return blocks.x(cell); }
    public int y(int cell) { return blocks.y(cell); }
    public int z(int cell) { return blocks.z(cell); }

    public boolean walkable(int cell) { return cell >= 0 && (stand.get(cell) || crouch.get(cell)); }
    public boolean crouchOnly(int cell) { return cell >= 0 && crouch.get(cell); }
    public int walkableCount() { return stand.cardinality() + crouch.cardinality(); }

    public double[] center(int cell) {
        double f = body.footprint() / 2.0;
        return new double[]{x(cell) + f, y(cell), z(cell) + f};
    }

    public int nearest(double px, double py, double pz, int radius) {
        double f = body.footprint() / 2.0;
        int cx = (int) Math.floor(px - f + 0.5), cy = (int) Math.floor(py + 0.05), cz = (int) Math.floor(pz - f + 0.5);
        int best = -1;
        double bestD = Double.MAX_VALUE;
        for (int dy = -radius; dy <= radius; dy++) for (int dx = -radius; dx <= radius; dx++) for (int dz = -radius; dz <= radius; dz++) {
            int c = cell(cx + dx, cy + dy, cz + dz);
            if (!walkable(c)) continue;
            double[] p = center(c);
            double d = (p[0] - px) * (p[0] - px) + 4 * (p[1] - py) * (p[1] - py) + (p[2] - pz) * (p[2] - pz);
            if (d < bestD) {
                bestD = d;
                best = c;
            }
        }
        return best;
    }

    int fit(int x, int y, int z) {
        int f = body.footprint(), clear = Integer.MAX_VALUE;
        boolean support = false;
        for (int i = 0; i < f; i++) for (int j = 0; j < f; j++) {
            if (!blocks.inside(x + i, y, z + j)) return 0;
            int h = 0;
            while (h < body.standCells() && !blocks.solid(x + i, y + h, z + j)) h++;
            clear = Math.min(clear, h);
            support |= blocks.solid(x + i, y - 1, z + j);
        }
        if (!support || clear < body.crouchCells()) return 0;
        return clear >= body.standCells() ? 2 : 1;
    }

    private void refit(int cell) {
        int fit = fit(x(cell), y(cell), z(cell));
        stand.set(cell, fit == 2);
        crouch.set(cell, fit == 1);
    }

    public boolean hasDoor(int x, int y, int z) {
        int f = body.footprint();
        for (int i = 0; i < f; i++) for (int j = 0; j < f; j++) for (int h = 0; h < body.standCells(); h++)
            if (blocks.door(x + i, y + h, z + j)) return true;
        return false;
    }

    public boolean hasBreakable(int x, int y, int z) {
        int f = body.footprint();
        for (int i = 0; i < f; i++) for (int j = 0; j < f; j++) for (int h = 0; h < body.standCells(); h++)
            if (blocks.breakable(x + i, y + h, z + j)) return true;
        return false;
    }

    private boolean clearAbove(int x, int y, int z, int from, int to) {
        int f = body.footprint();
        for (int i = 0; i < f; i++) for (int j = 0; j < f; j++) for (int h = from; h < to; h++)
            if (blocks.solid(x + i, y + h, z + j)) return false;
        return true;
    }


    public List<Edge> edges(int cell) {
        List<Edge> out = new ArrayList<>(4);
        if (!walkable(cell)) return out;
        int x = x(cell), y = y(cell), z = z(cell), h = body.crouchCells(), s = body.standCells();
        for (int[] d : DIRS) {
            int nx = x + d[0], nz = z + d[1];
            Edge e = null;
            int level = cell(nx, y, nz);
            if (walkable(level)) {
                boolean door = hasDoor(nx, y, nz) || hasDoor(x, y, z), brk = hasBreakable(nx, y, nz);
                e = brk ? edge(cell, level, Move.BREAK, 1 + costs.breakBlock())
                        : edge(cell, level, door ? Move.DOOR : Move.WALK, 1 + (door ? costs.door() : 0));
            }
            for (int up = 1; e == null && up <= body.maxJump(); up++) {
                if (!clearAbove(x, y, z, h, h + up)) break;
                int c = cell(nx, y + up, nz);
                if (!walkable(c)) continue;
                if (!crouchOnly(cell) && !clearAbove(x, y, z, s, s + up)) break;
                boolean step = up <= body.maxStep();
                e = edge(cell, c, step ? Move.STEP : Move.JUMP, 1 + (step ? costs.step() : costs.jumpPerBlock() * up));
            }
            for (int down = 1; e == null && down <= body.maxDrop(); down++) {
                if (!clearAbove(nx, y - down, nz, 0, h + down)) break;
                int c = cell(nx, y - down, nz);
                if (walkable(c) && (crouchOnly(cell) || clearAbove(nx, y - down, nz, 0, s + down))) e = edge(cell, c, Move.DROP, 1 + costs.dropPerBlock() * down);
            }
            if (e != null) out.add(e);
        }
        return out;
    }

    private Edge edge(int from, int to, Move move, double cost) {
        boolean crouched = crouchOnly(from) || crouchOnly(to);
        return new Edge(to, move, cost + (crouched ? costs.crouch() : 0), crouched);
    }

    public Edge edge(int from, int to) {
        for (Edge e : edges(from)) if (e.to() == to) return e;
        return null;
    }

    public long edgeCount() {
        long n = 0;
        for (int c = stand.nextSetBit(0); c >= 0; c = stand.nextSetBit(c + 1)) n += edges(c).size();
        for (int c = crouch.nextSetBit(0); c >= 0; c = crouch.nextSetBit(c + 1)) n += edges(c).size();
        return n;
    }


    public boolean coveredByBody(int x, int y, int z) {
        int f = body.footprint();
        for (int i = 0; i < f; i++) for (int j = 0; j < f; j++) if (walkable(cell(x - i, y, z - j))) return true;
        return false;
    }

    public boolean playerOnly(int x, int y, int z) {
        return blocks.inside(x, y, z) && !blocks.solid(x, y, z) && blocks.solid(x, y - 1, z) && !coveredByBody(x, y, z);
    }

    public int playerOnlyCount() {
        int n = 0;
        for (int i = 0; i < blocks.size(); i++) if (playerOnly(x(i), y(i), z(i))) n++;
        return n;
    }


    private int[] component;

    public int component(int cell) {
        if (!walkable(cell)) return -1;
        int[] comp = component;
        if (comp == null) component = comp = components();
        return comp[cell];
    }

    private int[] components() {
        int[] parent = new int[blocks.size()];
        for (int i = 0; i < parent.length; i++) parent[i] = i;
        for (int c = 0; c < parent.length; c++) {
            if (!walkable(c)) continue;
            for (Edge e : edges(c)) {
                int a = root(parent, c), b = root(parent, e.to());
                if (a != b) parent[a] = b;
            }
        }
        for (int c = 0; c < parent.length; c++) parent[c] = walkable(c) ? root(parent, c) : -1;
        return parent;
    }

    private static int root(int[] parent, int i) {
        while (parent[i] != i) i = parent[i] = parent[parent[i]];
        return i;
    }

    public int approach(double px, double py, double pz, double reach, int from) {
        int comp = from < 0 ? -1 : component(from), r = (int) Math.ceil(reach) + body.footprint();
        int best = -1;
        double bestD = Double.MAX_VALUE;
        for (int dy = -2; dy <= 2; dy++) for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
            int c = cell((int) Math.floor(px) + dx, (int) Math.floor(py) + dy, (int) Math.floor(pz) + dz);
            if (!walkable(c) || (comp >= 0 && component(c) != comp)) continue;
            double[] p = center(c);
            double d = Math.hypot(p[0] - px, p[2] - pz);
            if (d <= reach && d + Math.abs(p[1] - py) * 0.1 < bestD) {
                bestD = d + Math.abs(p[1] - py) * 0.1;
                best = c;
            }
        }
        return best;
    }

    public int setBlock(int x, int y, int z, boolean solid, boolean door) {
        return setBlock(x, y, z, solid, door, false);
    }

    public int setBlock(int x, int y, int z, boolean solid, boolean door, boolean breakable) {
        blocks.set(x, y, z, solid, door, breakable);
        component = null;
        int f = body.footprint(), changed = 0;
        for (int i = 0; i < f; i++) for (int j = 0; j < f; j++) for (int h = -body.standCells(); h <= 1; h++) {
            int c = cell(x - i, y + h, z - j);
            if (c < 0) continue;
            boolean was = walkable(c);
            refit(c);
            if (was != walkable(c)) {
                changed++;
                if (walkable(c)) rooms.adopt(c);
            }
        }
        return changed;
    }
}
