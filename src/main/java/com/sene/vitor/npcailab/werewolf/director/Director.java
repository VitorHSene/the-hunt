package com.sene.vitor.npcailab.werewolf.director;

import com.sene.vitor.npcailab.nav.RoomGraph;
import com.sene.vitor.npcailab.nav.WalkGrid;
import com.sene.vitor.npcailab.survival.MapLayout;
import com.sene.vitor.npcailab.survival.Survival;
import com.sene.vitor.npcailab.werewolf.WerewolfConfig;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Paces the hunt: when the wolf backs off and where it searches next.
 * Menace rises while the wolf is close to or sees the player and slowly falls; at the limit the wolf
 * goes back stage unless it is busy. Search hints pick a room near the player, or by the exit once
 * enough keys are found, never the player's exact spot. It returns log lines instead of logging, so
 * the caller decides what to print.
 */
public final class Director {

    private static final double GUARD_FLOOR_HEIGHT = 3;

    public enum Stage { FRONT, BACK }

    public record Hint(int id, Vector3d at, double radius, String why, int room) {}

    private static final double MAX_MENACE = 100;
    private static final double REFUSE_LOG_SECONDS = 5;
    private static final double PLAYER_LEFT_FACTOR = 1.5;
    private static final int NEAREST_CELL_RADIUS = 3;
    private static final double ROOM_HEIGHT_WEIGHT = 2;
    private static final int ROOF_MIN = 2;
    private static final int ROOF_MAX = 10;
    private static final int OPEN_SIDES = 4;
    private static final int FAR_EDGE_TRIES = 3;
    private static final int POINT_TRIES = 24;

    private final Random random = new Random();
    private final DirectorHooks hooks;
    private double menace;
    private Stage stage = Stage.FRONT;
    private double backLeft;
    private double sinceHint;
    private double refuseLogLeft;
    private Hint hint;
    private int nextId = 1;

    public Director(DirectorHooks hooks) {
        this.hooks = hooks;
    }

    public double menace() { return menace; }
    public void setMenace(double value) { menace = clampMenace(value); }
    public Stage stage() { return stage; }
    public Hint hint() { return hint; }

    public Hint order(Vector3d at) {
        hint = new Hint(nextId++, new Vector3d(at), 0, "admin order", -1);
        return hint;
    }

    public String tick(double dt, WerewolfConfig c, Vector3d player, Vector3d wolf, boolean seen, WalkGrid grid) {
        return tick(dt, c, player, wolf, seen, grid, null, null);
    }

    public String tick(double dt, WerewolfConfig c, Vector3d player, Vector3d wolf, boolean seen, WalkGrid grid,
                       String busy, String broke) {
        updateMenace(dt, c, player, wolf, seen);
        hooks.onTick(this, player, wolf);
        if (stage == Stage.BACK) return tickBackStage(dt, c, broke);

        refuseLogLeft -= dt;
        if (menace >= c.menaceBreak) {
            String backStage = tryBackStage(c, busy);
            if (backStage != null || busy == null) return backStage;
        }
        return tickHint(dt, c, player, wolf, grid);
    }

    private void updateMenace(double dt, WerewolfConfig c, Vector3d player, Vector3d wolf, boolean seen) {
        if (player != null && wolf != null && stage == Stage.FRONT) {
            double distance = player.distance(wolf);
            if (distance <= c.menaceNearDistance) {
                double closeness = 1 - distance / c.menaceNearDistance;
                menace += c.menacePerSecondNear * closeness * dt;
            }
            if (seen) menace += c.menacePerSecondSeen * dt;
        }
        menace = clampMenace(menace - c.menaceDecayPerSecond * dt);
    }

    private static double clampMenace(double value) {
        return Math.max(0, Math.min(MAX_MENACE, value));
    }

    private String tickBackStage(double dt, WerewolfConfig c, String broke) {
        if (broke != null) {
            stage = Stage.FRONT;
            sinceHint = 0;
            return String.format("director: back stage cut short, the wolf's senses took over (%s), menace %.0f",
                    broke, menace);
        }
        backLeft -= dt;
        if (backLeft > 0) return null;
        stage = Stage.FRONT;
        menace = c.menaceAfterBreak;
        sinceHint = c.hintEverySeconds;
        return String.format("director: front stage again, menace %.0f", menace);
    }

    private String tryBackStage(WerewolfConfig c, String busy) {
        if (busy != null) {
            if (refuseLogLeft > 0) return null;
            refuseLogLeft = REFUSE_LOG_SECONDS;
            return String.format("director: back stage refused, %s (menace %.0f)", busy, menace);
        }
        refuseLogLeft = 0;
        stage = Stage.BACK;
        backLeft = c.backStageSeconds;
        hooks.onBackStage(this);
        return String.format("director: menace %.0f, the wolf goes back stage for %.0fs", menace, c.backStageSeconds);
    }

    private String tickHint(double dt, WerewolfConfig c, Vector3d player, Vector3d wolf, WalkGrid grid) {
        sinceHint += dt;
        if (player == null || sinceHint < c.hintEverySeconds) return null;
        if (hint != null && hint.radius() > 0 && sinceHint < c.hintMaxSeconds
                && !hintDone(c, player, wolf)) return null;

        sinceHint = 0;
        double tension = menace / MAX_MENACE;
        double radius = c.hintRadiusCalm + (c.hintRadiusTense - c.hintRadiusCalm) * tension;
        boolean tense = tension >= c.hintTenseMenace / MAX_MENACE;
        boolean guarding = guarding(c);
        int room = grid == null ? -1 : guarding ? guardRoom(c, grid) : roomNear(player, radius, tense, grid);
        Vector3d at = room >= 0 ? edgeOf(room, wolf, grid) : pointNear(player, radius, grid);
        if (at == null) return null;

        hint = new Hint(nextId++, at, radius, String.format("menace %.0f", menace), room);
        String where = room >= 0 ? "room " + room + " along its walls" : "a point";
        if (guarding) where += ", guarding the exit floor (" + Survival.keysFound() + " keys)";
        return String.format("director: hint %d, search %s near %.0f %.0f %.0f (within %.0f of the player, menace %.0f)",
                hint.id(), where, at.x, at.y, at.z, radius, menace);
    }

    public static boolean guarding(WerewolfConfig c) {
        return c.guardFromKeys > 0 && Survival.keysFound() >= c.guardFromKeys && exitDoor() != null;
    }

    public static boolean inGuardZone(RoomGraph.Region r, WerewolfConfig c) {
        MapLayout.Spot door = exitDoor();
        if (door == null) return true;
        double flat = Math.hypot(r.x() - door.x, r.z() - door.z);
        return Math.abs(r.y() - door.y) < GUARD_FLOOR_HEIGHT && flat >= c.guardMinDistance && flat <= c.guardRadius;
    }

    private static MapLayout.Spot exitDoor() {
        List<MapLayout.Spot> doors = Survival.layout().spots(MapLayout.Type.door);
        return doors.isEmpty() ? null : doors.get(0);
    }

    private int guardRoom(WerewolfConfig c, WalkGrid grid) {
        RoomGraph rooms = grid.rooms();
        List<Integer> candidates = new ArrayList<>();
        for (int i = 0; i < rooms.size(); i++) {
            if (isIndoorRoom(i, rooms, grid) && inGuardZone(rooms.region(i), c)) candidates.add(i);
        }
        if (hint != null && candidates.size() > 1) candidates.remove((Integer) hint.room());
        return candidates.isEmpty() ? -1 : candidates.get(random.nextInt(candidates.size()));
    }

    private boolean hintDone(WerewolfConfig c, Vector3d player, Vector3d wolf) {
        boolean reached = wolf != null && wolf.distance(hint.at()) <= c.hintReachedDistance;
        boolean playerLeft = player.distance(hint.at()) > hint.radius() * PLAYER_LEFT_FACTOR;
        return reached || playerLeft;
    }

    private int roomNear(Vector3d player, double radius, boolean tense, WalkGrid grid) {
        RoomGraph rooms = grid.rooms();
        int own = rooms.regionOf(grid.nearest(player.x, player.y, player.z, NEAREST_CELL_RADIUS));
        List<Integer> candidates = new ArrayList<>();
        if (own >= 0 && isIndoorRoom(own, rooms, grid)) candidates.add(own);

        if (tense && own >= 0) addNeighbourRooms(candidates, own, rooms, grid);
        else addRoomsWithin(candidates, player, radius, rooms, grid);

        if (hint != null && candidates.size() > 1) candidates.remove((Integer) hint.room());
        return candidates.isEmpty() ? -1 : candidates.get(random.nextInt(candidates.size()));
    }

    private static void addNeighbourRooms(List<Integer> candidates, int own, RoomGraph rooms, WalkGrid grid) {
        for (int neighbour : rooms.links(own).keySet()) {
            if (!rooms.region(neighbour).doorway()) {
                addRoom(candidates, neighbour, rooms, grid);
                continue;
            }
            for (int beyondDoor : rooms.links(neighbour).keySet()) addRoom(candidates, beyondDoor, rooms, grid);
        }
    }

    private static void addRoomsWithin(List<Integer> candidates, Vector3d player, double radius, RoomGraph rooms,
                                       WalkGrid grid) {
        for (int i = 0; i < rooms.size(); i++) {
            RoomGraph.Region r = rooms.region(i);
            if (r.doorway() || !indoors(grid, r.cell())) continue;
            double flat = Math.hypot(r.x() - player.x, r.z() - player.z);
            double distance = flat + Math.abs(r.y() - player.y) * ROOM_HEIGHT_WEIGHT;
            if (distance <= radius) addRoom(candidates, i, rooms, grid);
        }
    }

    private static boolean isIndoorRoom(int room, RoomGraph rooms, WalkGrid grid) {
        RoomGraph.Region r = rooms.region(room);
        return !r.doorway() && indoors(grid, r.cell());
    }

    private static void addRoom(List<Integer> candidates, int room, RoomGraph rooms, WalkGrid grid) {
        if (room >= 0 && isIndoorRoom(room, rooms, grid) && !candidates.contains(room)) candidates.add(room);
    }

    static boolean indoors(WalkGrid grid, int cell) {
        for (int h = ROOF_MIN; h <= ROOF_MAX; h++) {
            if (grid.blocks().solid(grid.x(cell), grid.y(cell) + h, grid.z(cell))) return true;
        }
        return false;
    }

    private Vector3d edgeOf(int room, Vector3d wolf, WalkGrid grid) {
        List<Integer> edge = wallCells(room, grid);
        int pick = edge.get(random.nextInt(edge.size()));
        if (wolf != null) pick = farFromWolf(pick, edge, wolf, grid);
        double[] p = grid.center(pick);
        return new Vector3d(p[0], p[1], p[2]);
    }

    public static List<Integer> wallCells(int room, WalkGrid grid) {
        RoomGraph rooms = grid.rooms();
        List<Integer> edge = new ArrayList<>();
        for (int cell : rooms.cells(room)) {
            long sidesInRoom = grid.edges(cell).stream().filter(e -> rooms.regionOf(e.to()) == room).count();
            if (sidesInRoom < OPEN_SIDES && indoors(grid, cell)) edge.add(cell);
        }
        if (edge.isEmpty()) edge.add(rooms.region(room).cell());
        return edge;
    }

    private int farFromWolf(int pick, List<Integer> edge, Vector3d wolf, WalkGrid grid) {
        int far = pick;
        for (int k = 0; k < FAR_EDGE_TRIES; k++) {
            int candidate = edge.get(random.nextInt(edge.size()));
            if (flatDistance(grid.center(candidate), wolf) > flatDistance(grid.center(far), wolf)) far = candidate;
        }
        return far;
    }

    private static double flatDistance(double[] at, Vector3d to) {
        return Math.hypot(at[0] - to.x, at[2] - to.z);
    }

    private Vector3d pointNear(Vector3d player, double radius, WalkGrid grid) {
        for (int i = 0; i < POINT_TRIES; i++) {
            double angle = random.nextDouble() * Math.PI * 2;
            double distance = radius * (0.5 + 0.5 * random.nextDouble());
            double x = player.x + Math.sin(angle) * distance;
            double z = player.z + Math.cos(angle) * distance;
            if (grid == null) return new Vector3d(x, player.y, z);
            int cell = grid.nearest(x, player.y, z, NEAREST_CELL_RADIUS);
            if (cell >= 0 && indoors(grid, cell)) {
                double[] p = grid.center(cell);
                return new Vector3d(p[0], p[1], p[2]);
            }
        }
        return null;
    }
}
