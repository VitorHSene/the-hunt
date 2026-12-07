package com.sene.vitor.npcailab.werewolf.director;

import com.sene.vitor.npcailab.nav.RoomGraph;
import com.sene.vitor.npcailab.nav.WalkGrid;
import com.sene.vitor.npcailab.werewolf.WerewolfConfig;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public final class Director {

    public enum Stage { FRONT, BACK }

    public record Hint(int id, Vector3d at, double radius, String why, int room) {}

    private final Random random = new Random();
    private final DirectorHooks hooks;
    private double menace;
    private Stage stage = Stage.FRONT;
    private static final double REFUSE_LOG_SECONDS = 5;
    private double backLeft, sinceHint, refuseLogLeft;
    private Hint hint;
    private int nextId = 1;

    public Director(DirectorHooks hooks) {
        this.hooks = hooks;
    }

    public double menace() { return menace; }
    public void setMenace(double value) { menace = Math.max(0, Math.min(100, value)); }
    public Stage stage() { return stage; }
    public Hint hint() { return hint; }

    public Hint order(Vector3d at) {
        hint = new Hint(nextId++, new Vector3d(at), 0, "admin order", -1);
        return hint;
    }

    public String tick(double dt, WerewolfConfig c, Vector3d player, Vector3d wolf, boolean seen, WalkGrid grid) {
        return tick(dt, c, player, wolf, seen, grid, null, null);
    }

    public String tick(double dt, WerewolfConfig c, Vector3d player, Vector3d wolf, boolean seen, WalkGrid grid, String busy, String broke) {
        if (player != null && wolf != null && stage == Stage.FRONT) {
            double d = player.distance(wolf);
            if (d <= c.menaceNearDistance) menace += c.menacePerSecondNear * (1 - d / c.menaceNearDistance) * dt;
            if (seen) menace += c.menacePerSecondSeen * dt;
        }
        menace = Math.max(0, Math.min(100, menace - c.menaceDecayPerSecond * dt));
        hooks.onTick(this, player, wolf);
        if (stage == Stage.BACK && broke != null) {
            stage = Stage.FRONT;
            sinceHint = 0;
            return String.format("director: back stage cut short, the wolf's senses took over (%s), menace %.0f", broke, menace);
        }
        if (stage == Stage.BACK) {
            backLeft -= dt;
            if (backLeft > 0) return null;
            stage = Stage.FRONT;
            menace = c.menaceAfterBreak;
            sinceHint = c.hintEverySeconds;
            return String.format("director: front stage again, menace %.0f", menace);
        }
        refuseLogLeft -= dt;
        if (menace >= c.menaceBreak && busy != null) {
            if (refuseLogLeft <= 0) {
                refuseLogLeft = REFUSE_LOG_SECONDS;
                return String.format("director: back stage refused, %s (menace %.0f)", busy, menace);
            }
        } else if (menace >= c.menaceBreak) {
            refuseLogLeft = 0;
            stage = Stage.BACK;
            backLeft = c.backStageSeconds;
            hooks.onBackStage(this);
            return String.format("director: menace %.0f, the wolf goes back stage for %.0fs", menace, c.backStageSeconds);
        }
        sinceHint += dt;
        if (player == null || sinceHint < c.hintEverySeconds) return null;
        if (hint != null && hint.radius() > 0 && sinceHint < c.hintMaxSeconds) {
            boolean reached = wolf != null && wolf.distance(hint.at()) <= c.hintReachedDistance;
            boolean playerLeft = player.distance(hint.at()) > hint.radius() * 1.5;
            if (!reached && !playerLeft) return null;
        }
        sinceHint = 0;
        double t = menace / 100, radius = c.hintRadiusCalm + (c.hintRadiusTense - c.hintRadiusCalm) * t;
        int room = grid == null ? -1 : roomNear(player, radius, t >= c.hintTenseMenace / 100, grid);
        Vector3d at = room >= 0 ? edgeOf(room, wolf, grid) : pointNear(player, radius, grid);
        if (at == null) return null;
        hint = new Hint(nextId++, at, radius, String.format("menace %.0f", menace), room);
        return String.format("director: hint %d, search %s near %.0f %.0f %.0f (within %.0f of the player, menace %.0f)", hint.id(),
                room >= 0 ? "room " + room + " along its walls" : "a point", at.x, at.y, at.z, radius, menace);
    }

    private int roomNear(Vector3d player, double radius, boolean tense, WalkGrid grid) {
        RoomGraph rooms = grid.rooms();
        int own = rooms.regionOf(grid.nearest(player.x, player.y, player.z, 3));
        List<Integer> near = new ArrayList<>();
        if (own >= 0 && !rooms.region(own).doorway() && indoors(grid, rooms.region(own).cell())) near.add(own);
        if (tense && own >= 0) {
            for (int door : rooms.links(own).keySet()) {
                if (!rooms.region(door).doorway()) addRoom(near, door, rooms, grid);
                else for (int next : rooms.links(door).keySet()) addRoom(near, next, rooms, grid);
            }
        } else {
            for (int i = 0; i < rooms.size(); i++) {
                RoomGraph.Region r = rooms.region(i);
                if (!r.doorway() && indoors(grid, r.cell()) && Math.hypot(r.x() - player.x, r.z() - player.z) + Math.abs(r.y() - player.y) * 2 <= radius) addRoom(near, i, rooms, grid);
            }
        }
        if (hint != null && near.size() > 1) near.remove((Integer) hint.room());
        return near.isEmpty() ? -1 : near.get(random.nextInt(near.size()));
    }

    private static void addRoom(List<Integer> list, int room, RoomGraph rooms, WalkGrid grid) {
        if (room >= 0 && !rooms.region(room).doorway() && indoors(grid, rooms.region(room).cell()) && !list.contains(room)) list.add(room);
    }

    static boolean indoors(WalkGrid grid, int cell) {
        for (int h = 2; h <= 10; h++) if (grid.blocks().solid(grid.x(cell), grid.y(cell) + h, grid.z(cell))) return true;
        return false;
    }

    private Vector3d edgeOf(int room, Vector3d wolf, WalkGrid grid) {
        RoomGraph rooms = grid.rooms();
        List<Integer> edge = new ArrayList<>();
        for (int c : rooms.cells(room)) {
            long inside = grid.edges(c).stream().filter(e -> rooms.regionOf(e.to()) == room).count();
            if (inside < 4 && indoors(grid, c)) edge.add(c);
        }
        if (edge.isEmpty()) edge.add(rooms.region(room).cell());
        int pick = edge.get(random.nextInt(edge.size()));
        if (wolf != null) {
            int far = pick;
            for (int k = 0; k < 3; k++) {
                int c = edge.get(random.nextInt(edge.size()));
                double[] a = grid.center(c), b = grid.center(far);
                if (Math.hypot(a[0] - wolf.x, a[2] - wolf.z) > Math.hypot(b[0] - wolf.x, b[2] - wolf.z)) far = c;
            }
            pick = far;
        }
        double[] p = grid.center(pick);
        return new Vector3d(p[0], p[1], p[2]);
    }

    private Vector3d pointNear(Vector3d player, double radius, WalkGrid grid) {
        for (int i = 0; i < 24; i++) {
            double a = random.nextDouble() * Math.PI * 2, r = radius * (0.5 + 0.5 * random.nextDouble());
            double x = player.x + Math.sin(a) * r, z = player.z + Math.cos(a) * r;
            if (grid == null) return new Vector3d(x, player.y, z);
            int c = grid.nearest(x, player.y, z, 3);
            if (c >= 0 && indoors(grid, c)) {
                double[] p = grid.center(c);
                return new Vector3d(p[0], p[1], p[2]);
            }
        }
        return null;
    }
}
