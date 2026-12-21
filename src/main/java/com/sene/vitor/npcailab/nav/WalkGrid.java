package com.sene.vitor.npcailab.nav;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.function.IntUnaryOperator;

/**
 * The cells the werewolf can stand in, made from a block snapshot and the wolf's body size.
 * A cell is the minimum corner of the wolf's footprint, so a wide body never clips through a gap that
 * only fits a player. Edges are built on demand, not stored. setBlock refits only the cells the body
 * could overlap, so a door opening mid-match needs no full rebuild.
 */
public final class WalkGrid {

    public enum Move { WALK, STEP, JUMP, DROP, DOOR, BREAK }

    public record Edge(int to, Move move, double cost, boolean crouch) {}

    public record Costs(double step, double jumpPerBlock, double dropPerBlock, double door, double crouch,
                        double breakBlock) {
        public static final Costs DEFAULT = new Costs(0.5, 1, 0.5, 4, 1, 12);
    }

    private enum Fit { BLOCKED, CROUCH, STAND }

    private static final int[][] NEIGHBOURS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
    private static final double BASE_MOVE_COST = 1;
    private static final double FEET_EPSILON = 0.05;
    private static final double NEAREST_VERTICAL_WEIGHT = 4;
    private static final int APPROACH_FLOORS = 2;
    private static final double APPROACH_HEIGHT_TIEBREAK = 0.1;

    final BlockSnapshot blocks;
    final Body body;
    final Costs costs;
    private final BitSet standCells = new BitSet();
    private final BitSet crouchCells = new BitSet();
    RoomGraph rooms;
    private int[] component;

    private WalkGrid(BlockSnapshot blocks, Body body, Costs costs) {
        this.blocks = blocks;
        this.body = body;
        this.costs = costs;
    }

    public static WalkGrid build(BlockSnapshot blocks, Body body, Costs costs, IntUnaryOperator band) {
        WalkGrid grid = new WalkGrid(blocks, body, costs);
        for (int cell = 0; cell < blocks.size(); cell++) grid.refit(cell);
        grid.rooms = RoomGraph.build(grid, band);
        return grid;
    }

    public BlockSnapshot blocks() { return blocks; }
    public Body body() { return body; }
    public RoomGraph rooms() { return rooms; }

    public int cell(int x, int y, int z) { return blocks.index(x, y, z); }
    public int x(int cell) { return blocks.x(cell); }
    public int y(int cell) { return blocks.y(cell); }
    public int z(int cell) { return blocks.z(cell); }

    public boolean walkable(int cell) {
        return cell >= 0 && (standCells.get(cell) || crouchCells.get(cell));
    }

    public boolean crouchOnly(int cell) {
        return cell >= 0 && crouchCells.get(cell);
    }

    public int walkableCount() {
        return standCells.cardinality() + crouchCells.cardinality();
    }

    public double[] center(int cell) {
        double half = body.footprint() / 2.0;
        return new double[]{x(cell) + half, y(cell), z(cell) + half};
    }

    public int nearest(double px, double py, double pz, int radius) {
        double half = body.footprint() / 2.0;
        int cx = (int) Math.floor(px - half + 0.5);
        int cy = (int) Math.floor(py + FEET_EPSILON);
        int cz = (int) Math.floor(pz - half + 0.5);

        int best = -1;
        double bestScore = Double.MAX_VALUE;
        for (int dy = -radius; dy <= radius; dy++) {
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    int candidate = cell(cx + dx, cy + dy, cz + dz);
                    if (!walkable(candidate)) continue;
                    double score = nearestScore(center(candidate), px, py, pz);
                    if (score < bestScore) {
                        bestScore = score;
                        best = candidate;
                    }
                }
            }
        }
        return best;
    }

    private static double nearestScore(double[] at, double px, double py, double pz) {
        double dx = at[0] - px;
        double dy = at[1] - py;
        double dz = at[2] - pz;
        return dx * dx + NEAREST_VERTICAL_WEIGHT * dy * dy + dz * dz;
    }

    private Fit fit(int x, int y, int z) {
        int footprint = body.footprint();
        int headroom = Integer.MAX_VALUE;
        boolean supported = false;
        for (int i = 0; i < footprint; i++) {
            for (int j = 0; j < footprint; j++) {
                if (!blocks.inside(x + i, y, z + j)) return Fit.BLOCKED;
                headroom = Math.min(headroom, headroom(x + i, y, z + j));
                supported |= blocks.solid(x + i, y - 1, z + j);
            }
        }
        if (!supported || headroom < body.crouchCells()) return Fit.BLOCKED;
        return headroom >= body.standCells() ? Fit.STAND : Fit.CROUCH;
    }

    private int headroom(int x, int y, int z) {
        int free = 0;
        while (free < body.standCells() && !blocks.solid(x, y + free, z)) free++;
        return free;
    }

    private void refit(int cell) {
        Fit fit = fit(x(cell), y(cell), z(cell));
        standCells.set(cell, fit == Fit.STAND);
        crouchCells.set(cell, fit == Fit.CROUCH);
    }

    public boolean hasDoor(int x, int y, int z) {
        int footprint = body.footprint();
        for (int i = 0; i < footprint; i++) {
            for (int j = 0; j < footprint; j++) {
                for (int h = 0; h < body.standCells(); h++) {
                    if (blocks.door(x + i, y + h, z + j)) return true;
                }
            }
        }
        return false;
    }

    public boolean hasBreakable(int x, int y, int z) {
        int footprint = body.footprint();
        for (int i = 0; i < footprint; i++) {
            for (int j = 0; j < footprint; j++) {
                for (int h = 0; h < body.standCells(); h++) {
                    if (blocks.breakable(x + i, y + h, z + j)) return true;
                }
            }
        }
        return false;
    }

    private boolean clearBetween(int x, int y, int z, int fromHeight, int toHeight) {
        int footprint = body.footprint();
        for (int i = 0; i < footprint; i++) {
            for (int j = 0; j < footprint; j++) {
                for (int h = fromHeight; h < toHeight; h++) {
                    if (blocks.solid(x + i, y + h, z + j)) return false;
                }
            }
        }
        return true;
    }

    public List<Edge> edges(int cell) {
        List<Edge> out = new ArrayList<>(NEIGHBOURS.length);
        if (!walkable(cell)) return out;
        for (int[] offset : NEIGHBOURS) {
            int nx = x(cell) + offset[0];
            int nz = z(cell) + offset[1];
            Edge edge = levelEdge(cell, nx, nz);
            if (edge == null) edge = climbEdge(cell, nx, nz);
            if (edge == null) edge = dropEdge(cell, nx, nz);
            if (edge != null) out.add(edge);
        }
        return out;
    }

    private Edge levelEdge(int from, int nx, int nz) {
        int y = y(from);
        int to = cell(nx, y, nz);
        if (!walkable(to)) return null;
        if (hasBreakable(nx, y, nz)) return edge(from, to, Move.BREAK, BASE_MOVE_COST + costs.breakBlock());
        boolean door = hasDoor(nx, y, nz) || hasDoor(x(from), y, z(from));
        if (door) return edge(from, to, Move.DOOR, BASE_MOVE_COST + costs.door());
        return edge(from, to, Move.WALK, BASE_MOVE_COST);
    }

    private Edge climbEdge(int from, int nx, int nz) {
        int x = x(from);
        int y = y(from);
        int z = z(from);
        int crouchHeight = body.crouchCells();
        int standHeight = body.standCells();
        for (int rise = 1; rise <= body.maxJump(); rise++) {
            if (!clearBetween(x, y, z, crouchHeight, crouchHeight + rise)) return null;
            int to = cell(nx, y + rise, nz);
            if (!walkable(to)) continue;
            if (!crouchOnly(from) && !clearBetween(x, y, z, standHeight, standHeight + rise)) return null;
            if (rise <= body.maxStep()) return edge(from, to, Move.STEP, BASE_MOVE_COST + costs.step());
            return edge(from, to, Move.JUMP, BASE_MOVE_COST + costs.jumpPerBlock() * rise);
        }
        return null;
    }

    private Edge dropEdge(int from, int nx, int nz) {
        int y = y(from);
        int crouchHeight = body.crouchCells();
        int standHeight = body.standCells();
        for (int fall = 1; fall <= body.maxDrop(); fall++) {
            int landingY = y - fall;
            if (!clearBetween(nx, landingY, nz, 0, crouchHeight + fall)) return null;
            int to = cell(nx, landingY, nz);
            if (!walkable(to)) continue;
            boolean fitsStanding = crouchOnly(from) || clearBetween(nx, landingY, nz, 0, standHeight + fall);
            if (fitsStanding) return edge(from, to, Move.DROP, BASE_MOVE_COST + costs.dropPerBlock() * fall);
        }
        return null;
    }

    private Edge edge(int from, int to, Move move, double cost) {
        boolean crouched = crouchOnly(from) || crouchOnly(to);
        double crouchCost = crouched ? costs.crouch() : 0;
        return new Edge(to, move, cost + crouchCost, crouched);
    }

    public Edge edge(int from, int to) {
        for (Edge e : edges(from)) {
            if (e.to() == to) return e;
        }
        return null;
    }

    public long edgeCount() {
        long count = 0;
        for (int c = standCells.nextSetBit(0); c >= 0; c = standCells.nextSetBit(c + 1)) count += edges(c).size();
        for (int c = crouchCells.nextSetBit(0); c >= 0; c = crouchCells.nextSetBit(c + 1)) count += edges(c).size();
        return count;
    }

    public boolean coveredByBody(int x, int y, int z) {
        int footprint = body.footprint();
        for (int i = 0; i < footprint; i++) {
            for (int j = 0; j < footprint; j++) {
                if (walkable(cell(x - i, y, z - j))) return true;
            }
        }
        return false;
    }

    public boolean playerOnly(int x, int y, int z) {
        boolean playerFits = blocks.inside(x, y, z) && !blocks.solid(x, y, z) && blocks.solid(x, y - 1, z);
        return playerFits && !coveredByBody(x, y, z);
    }

    public int playerOnlyCount() {
        int count = 0;
        for (int i = 0; i < blocks.size(); i++) {
            if (playerOnly(x(i), y(i), z(i))) count++;
        }
        return count;
    }

    public int component(int cell) {
        if (!walkable(cell)) return -1;
        if (component == null) component = components();
        return component[cell];
    }

    private int[] components() {
        int[] parent = new int[blocks.size()];
        for (int i = 0; i < parent.length; i++) parent[i] = i;
        for (int cell = 0; cell < parent.length; cell++) {
            if (!walkable(cell)) continue;
            for (Edge e : edges(cell)) {
                int a = root(parent, cell);
                int b = root(parent, e.to());
                if (a != b) parent[a] = b;
            }
        }
        for (int cell = 0; cell < parent.length; cell++) {
            parent[cell] = walkable(cell) ? root(parent, cell) : -1;
        }
        return parent;
    }

    private static int root(int[] parent, int i) {
        while (parent[i] != i) {
            parent[i] = parent[parent[i]];
            i = parent[i];
        }
        return i;
    }

    public int approach(double px, double py, double pz, double reach, int from) {
        int requiredComponent = from < 0 ? -1 : component(from);
        int radius = (int) Math.ceil(reach) + body.footprint();
        int bx = (int) Math.floor(px);
        int by = (int) Math.floor(py);
        int bz = (int) Math.floor(pz);

        int best = -1;
        double bestScore = Double.MAX_VALUE;
        for (int dy = -APPROACH_FLOORS; dy <= APPROACH_FLOORS; dy++) {
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    int candidate = cell(bx + dx, by + dy, bz + dz);
                    if (!walkable(candidate)) continue;
                    if (requiredComponent >= 0 && component(candidate) != requiredComponent) continue;
                    double[] at = center(candidate);
                    double flat = Math.hypot(at[0] - px, at[2] - pz);
                    if (flat > reach) continue;
                    double score = flat + Math.abs(at[1] - py) * APPROACH_HEIGHT_TIEBREAK;
                    if (score < bestScore) {
                        bestScore = score;
                        best = candidate;
                    }
                }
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
        int footprint = body.footprint();
        int changed = 0;
        for (int i = 0; i < footprint; i++) {
            for (int j = 0; j < footprint; j++) {
                for (int h = -body.standCells(); h <= 1; h++) {
                    int cell = cell(x - i, y + h, z - j);
                    if (cell < 0) continue;
                    boolean was = walkable(cell);
                    refit(cell);
                    if (was == walkable(cell)) continue;
                    changed++;
                    if (walkable(cell)) rooms.adopt(cell);
                }
            }
        }
        return changed;
    }
}
