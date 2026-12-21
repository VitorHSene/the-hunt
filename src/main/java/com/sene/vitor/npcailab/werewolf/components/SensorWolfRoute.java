package com.sene.vitor.npcailab.werewolf.components;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.entity.movement.MovementStatesComponent;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.npc.asset.builder.BuilderSupport;
import com.hypixel.hytale.server.npc.corecomponents.SensorBase;
import com.hypixel.hytale.server.npc.instructions.ExecutionSupport;
import com.hypixel.hytale.server.npc.sensorinfo.InfoProvider;
import com.hypixel.hytale.server.npc.sensorinfo.PositionProvider;
import com.hypixel.hytale.math.vector.Vector3dUtil;
import com.sene.vitor.npcailab.Perf;
import com.sene.vitor.npcailab.nav.PathRequest;
import com.sene.vitor.npcailab.nav.WalkGrid;
import com.sene.vitor.npcailab.werewolf.Werewolf;
import com.sene.vitor.npcailab.werewolf.WerewolfConfig;
import com.sene.vitor.npcailab.werewolf.WolfMind;
import com.sene.vitor.npcailab.werewolf.components.builders.BuilderSensorWolfRoute;
import com.hypixel.hytale.server.core.universe.world.ParticleUtil;
import com.hypixel.hytale.server.core.universe.world.World;
import org.joml.Vector3d;

import javax.annotation.Nonnull;

/**
 * Walks the wolf to a stored position along a grid path and points the engine at the next waypoint.
 * Path search is budgeted per tick and the wolf stands still while it runs. Big jumps and drops
 * follow a scripted arc, since the engine's movement cannot do them. When stuck it breaks the block
 * in its way, then skips ahead only if no player can see it, else drops the route.
 */
public class SensorWolfRoute extends SensorBase {

    private final int slot;
    private final int lookahead;
    private final double arrive, waypointRadius, replanDistance;
    private final long stuckMillis;
    private final boolean autoCrouch, openDoors;
    private final String slotName;
    private static final double ARRIVE_HEIGHT = 2.5;
    private static final int DOOR_LOOKAHEAD = 3;
    private static final double AT_CELL_RADIUS = 0.6;
    private static final int START_SEARCH_RADIUS = 3;
    private static final int GOAL_SEARCH_RADIUS = 4;
    private static final double STRAY_FLAT = 5;
    private static final double STRAY_HEIGHT = 4;

    private final PositionProvider waypoint = new PositionProvider();

    public SensorWolfRoute(@Nonnull BuilderSensorWolfRoute b, @Nonnull BuilderSupport s) {
        super(b);
        slot = b.getSlot(s);
        slotName = b.getSlotName(s);
        lookahead = b.getLookahead(s);
        arrive = b.getArriveDistance(s);
        waypointRadius = b.getWaypointRadius(s);
        replanDistance = b.getReplanDistance(s);
        stuckMillis = (long) (b.getStuckSeconds(s) * 1000);
        autoCrouch = b.isAutoCrouch(s);
        openDoors = b.isOpenDoors(s);
    }

    @Override
    public boolean matches(@Nonnull Ref<EntityStore> ref, @Nonnull ExecutionSupport support, double dt,
                           @Nonnull Store<EntityStore> store) {
        long started = Perf.start();
        boolean result = evaluate(ref, support, dt, store);
        Perf.stop("WolfRoute", started);
        return result;
    }

    private boolean evaluate(@Nonnull Ref<EntityStore> ref, @Nonnull ExecutionSupport support, double dt,
                           @Nonnull Store<EntityStore> store) {
        waypoint.clear();
        Werewolf wolf = Werewolf.get();
        WalkGrid grid = wolf == null ? null : wolf.nav().grid();
        Vector3d goal = support.getMarkedEntitySupport().getStoredPosition(slot);
        Vector3d pos = WolfSenses.position(store, ref);
        if (!super.matches(ref, support, dt, store) || grid == null || pos == null || !hasGoal(goal)) return false;

        WolfMind mind = WolfMind.of(ref);
        if (arrived(goal, pos)) {
            if (mind.routeGoal != null) mind.routeEnds.put(slotName, mind.routeNote = "arrived at " + slotName);
            mind.routeGoal = null;
            mind.routeCells = null;
            return false;
        }
        if (mind.leapStart > 0) {
            leap(store, ref, mind, pos, wolf);
            return true;
        }

        boolean goalMoved = mind.routeGoal == null || mind.routeGoal.distance(goal) > replanDistance;
        if (goalMoved || strayed(grid, mind, pos)) plan(grid, mind, pos, goal, wolf);
        if (mind.routeRequest != null) {
            PathRequest.Status status = advancePlan(mind, goal, wolf);
            if (status == PathRequest.Status.FAILED) return false;
            if (status == PathRequest.Status.RUNNING) {
                waypoint.setTarget(pos);
                return true;
            }
        }

        int[] cells = mind.routeCells;
        if (cells == null) return false;
        mind.routeIndex = nearestAhead(grid, cells, mind.routeIndex, pos);
        long now = System.currentTimeMillis();
        if (holdForBreakOrLeap(store, ref, grid, mind, cells, pos, now, wolf)) return true;

        if (mind.routeIndex != mind.progressIndex) {
            mind.progressIndex = mind.routeIndex;
            mind.progressMillis = now;
        } else if (now - mind.progressMillis > stuckMillis) {
            Boolean stuck = whenStuck(store, ref, grid, mind, cells, pos, now, wolf);
            if (stuck != null) return stuck;
        }

        steer(store, ref, grid, mind, cells, wolf);
        return true;
    }

    private static boolean hasGoal(Vector3d goal) {
        return !goal.equals(Vector3dUtil.MIN) && goal.lengthSquared() != 0;
    }

    private boolean arrived(Vector3d goal, Vector3d pos) {
        double flat = Math.hypot(goal.x - pos.x, goal.z - pos.z);
        return flat <= arrive && Math.abs(goal.y - pos.y) < ARRIVE_HEIGHT;
    }

    private PathRequest.Status advancePlan(WolfMind mind, Vector3d goal, Werewolf wolf) {
        PathRequest request = mind.routeRequest;
        PathRequest.Status status = request.step(wolf.config().pathBudgetPerTick);
        if (status == PathRequest.Status.FOUND) {
            PathRequest.Path path = request.path();
            mind.routeCells = path.cells();
            mind.routeIndex = 0;
            mind.routeNote = String.format("route to %s: %d cells, %d regions, %d nodes%s", slotName,
                    path.cells().length, path.regions().size(), request.expanded(),
                    path.usedFallback() ? " (fallback A*)" : "");
            mind.routeRequest = null;
        } else if (status == PathRequest.Status.FAILED) {
            mind.routeEnds.put(slotName, mind.routeNote = "no route to " + slotName + " at " + fmt(goal));
            mind.routeRequest = null;
            mind.routeCells = null;
        }
        return status;
    }

    private Boolean whenStuck(Store<EntityStore> store, Ref<EntityStore> ref, WalkGrid grid, WolfMind mind,
                              int[] cells, Vector3d pos, long now, Werewolf wolf) {
        if (startBreak(grid, mind, cells, now, wolf, "stuck at a door")) {
            mind.progressMillis = now;
            return null;
        }
        if (skipAheadUnseen(store, ref, grid, mind, cells, pos, now, wolf)) return true;

        double[] c = grid.center(cells[mind.routeIndex]);
        mind.routeNote = String.format("stuck at %.0f %.0f %.0f on the way to %s", c[0], c[1], c[2], slotName);
        mind.routeEnds.put(slotName, mind.routeNote);
        mind.routeCells = null;
        mind.progressIndex = -1;
        return false;
    }

    private boolean skipAheadUnseen(Store<EntityStore> store, Ref<EntityStore> ref, WalkGrid grid, WolfMind mind,
                                    int[] cells, Vector3d pos, long now, Werewolf wolf) {
        var config = wolf.config();
        int skip = Math.min(cells.length - 1, mind.routeIndex + config.unstuckSkipCells);
        if (skip <= mind.routeIndex) return false;
        if (WolfSenses.seenByAPlayer(store, grid, pos, config.unstuckViewDistance)) return false;
        double[] to = grid.center(cells[skip]);
        if (!WolfSenses.moveTo(store, ref, to[0], to[1], to[2])) return false;
        wolf.log("unstuck: %.1f %.1f %.1f -> %.1f %.1f %.1f on the way to %s (nobody looking)",
                pos.x, pos.y, pos.z, to[0], to[1], to[2], slotName);
        mind.routeIndex = skip;
        mind.progressIndex = skip;
        mind.progressMillis = now;
        return true;
    }

    private void steer(Store<EntityStore> store, Ref<EntityStore> ref, WalkGrid grid, WolfMind mind, int[] cells,
                       Werewolf wolf) {
        int i = mind.routeIndex;
        int end = straightRunEnd(grid, cells, i);
        double[] c = grid.center(cells[end]);
        mind.waypoint = new Vector3d(c[0], c[1], c[2]);
        waypoint.setTarget(mind.waypoint);
        if (autoCrouch) {
            MovementStatesComponent m = store.getComponent(ref, MovementStatesComponent.getComponentType());
            if (m != null) m.getMovementStates().crouching = crouchedAt(grid, cells, i);
        }
        if (!openDoors) return;
        int last = Math.min(cells.length - 1, i + DOOR_LOOKAHEAD);
        for (int k = i; k <= last; k++) {
            if (hasDoor(grid, cells[k])) wolf.nav().openDoors(store, grid, cells[k]);
        }
    }

    private int straightRunEnd(WalkGrid grid, int[] cells, int i) {
        WalkGrid.Edge into = i > 0 ? grid.edge(cells[i - 1], cells[i]) : null;
        if (into != null && !plainWalk(into)) return i;
        int end = Math.min(cells.length - 1, i + lookahead);
        for (int k = i + 1; k <= end; k++) {
            WalkGrid.Edge e = grid.edge(cells[k - 1], cells[k]);
            if (e == null || !plainWalk(e)) return k;
        }
        return end;
    }

    private static boolean plainWalk(WalkGrid.Edge e) {
        return e.move() == WalkGrid.Move.WALK && !e.crouch();
    }

    private boolean holdForBreakOrLeap(Store<EntityStore> store, Ref<EntityStore> ref, WalkGrid grid, WolfMind mind,
                                       int[] cells, Vector3d pos, long now, Werewolf wolf) {
        if (mind.breakCell >= 0) return windUpBreak(store, grid, mind, pos, now, wolf);

        int i = mind.routeIndex;
        if (i <= 0 || i >= cells.length) return false;
        WalkGrid.Edge into = grid.edge(cells[i - 1], cells[i]);
        if (into == null || !standingAt(grid.center(cells[i - 1]), pos)) return false;
        if (into.move() == WalkGrid.Move.BREAK) return startBreak(grid, mind, cells, now, wolf, "in the way");

        int dy = grid.y(cells[i]) - grid.y(cells[i - 1]);
        if (!isLeap(into, dy, wolf.config())) return false;
        startLeap(store, ref, mind, pos, grid.center(cells[i]), dy, now, wolf);
        return true;
    }

    private boolean windUpBreak(Store<EntityStore> store, WalkGrid grid, WolfMind mind, Vector3d pos, long now,
                                Werewolf wolf) {
        if (now < mind.breakAt) {
            hold(pos);
            return true;
        }
        int target = mind.breakCell;
        mind.breakCell = -1;
        mind.progressMillis = now;
        World world = store.getExternalData().getWorld();
        world.execute(() -> wolf.nav().breakCell(store, grid, target, slotName));
        return false;
    }

    private static boolean standingAt(double[] cellCenter, Vector3d pos) {
        double flat = Math.hypot(cellCenter[0] - pos.x, cellCenter[2] - pos.z);
        return flat <= AT_CELL_RADIUS && Math.abs(cellCenter[1] - pos.y) <= 1;
    }

    private static boolean isLeap(WalkGrid.Edge into, int dy, WerewolfConfig c) {
        boolean bigJump = into.move() == WalkGrid.Move.JUMP && dy >= c.leapMinUp;
        boolean bigDrop = into.move() == WalkGrid.Move.DROP && -dy >= c.leapMinDrop;
        return bigJump || bigDrop;
    }

    private void startLeap(Store<EntityStore> store, Ref<EntityStore> ref, WolfMind mind, Vector3d pos, double[] to,
                           int dy, long now, Werewolf wolf) {
        WerewolfConfig c = wolf.config();
        mind.leapFrom = new Vector3d(pos);
        mind.leapTo = to;
        mind.leapStart = now;
        mind.leapSeconds = c.leapSeconds + c.leapSecondsPerBlock * Math.abs(dy);
        WolfSenses.sound(c.leapSound, pos.x, pos.y, pos.z, store);
        wolf.log("leap: %s %d from %.1f %.1f %.1f to %.1f %.1f %.1f", dy > 0 ? "up" : "down", Math.abs(dy),
                pos.x, pos.y, pos.z, to[0], to[1], to[2]);
        leap(store, ref, mind, pos, wolf);
    }

    private boolean startBreak(WalkGrid grid, WolfMind mind, int[] cells, long now, Werewolf wolf, String why) {
        int i = mind.routeIndex;
        if (i <= 0 || i >= cells.length || mind.breakCell >= 0) return false;
        int target = cells[i];
        int x = grid.x(target);
        int y = grid.y(target);
        int z = grid.z(target);
        boolean breakable = grid.hasDoor(x, y, z) || grid.hasBreakable(x, y, z);
        if (!breakable || target == mind.breakTried) return false;
        mind.breakCell = target;
        mind.breakTried = target;
        mind.breakAt = now + (long) (wolf.config().breakSeconds * 1000);
        wolf.log("break: wind-up at %d %d %d (%s)", x, y, z, why);
        return true;
    }

    private void hold(Vector3d pos) {
        waypoint.setTarget(pos);
    }

    private void leap(Store<EntityStore> store, Ref<EntityStore> ref, WolfMind mind, Vector3d pos, Werewolf wolf) {
        WerewolfConfig c = wolf.config();
        double elapsed = (System.currentTimeMillis() - mind.leapStart) / 1000.0;
        double t = (elapsed - c.leapWindUpSeconds) / mind.leapSeconds;
        MovementStatesComponent m = store.getComponent(ref, MovementStatesComponent.getComponentType());
        if (m != null) m.getMovementStates().crouching = t < 0;
        hold(pos);
        if (t < 0) return;

        Vector3d from = mind.leapFrom;
        double[] to = mind.leapTo;
        if (t >= 1) {
            land(store, ref, mind, to, wolf);
            return;
        }
        double apex = Math.max(from.y, to[1]) + c.leapArc;
        double control = 2 * apex - (from.y + to[1]) / 2;
        double u = 1 - t;
        double x = from.x + (to[0] - from.x) * t;
        double y = u * u * from.y + 2 * u * t * control + t * t * to[1];
        double z = from.z + (to[2] - from.z) * t;
        WolfSenses.moveTo(store, ref, x, y, z);
    }

    private void land(Store<EntityStore> store, Ref<EntityStore> ref, WolfMind mind, double[] at, Werewolf wolf) {
        WerewolfConfig c = wolf.config();
        WolfSenses.moveTo(store, ref, at[0], at[1], at[2]);
        mind.leapStart = 0;
        mind.progressMillis = System.currentTimeMillis();
        WolfSenses.sound(c.leapLandSound, at[0], at[1], at[2], store);
        if (!c.leapLandParticle.isBlank()) {
            ParticleUtil.spawnParticleEffect(c.leapLandParticle, new Vector3d(at[0], at[1] + 0.1, at[2]), store);
        }
        wolf.log("leap: landed at %.1f %.1f %.1f", at[0], at[1], at[2]);
    }

    private void plan(WalkGrid grid, WolfMind mind, Vector3d pos, Vector3d goal, Werewolf wolf) {
        mind.routeGoal = new Vector3d(goal);
        mind.progressIndex = -1;
        mind.routeCells = null;
        mind.breakTried = -1;
        int start = grid.nearest(pos.x, pos.y, pos.z, START_SEARCH_RADIUS);
        int target = grid.nearest(goal.x, goal.y, goal.z, GOAL_SEARCH_RADIUS);
        if (start >= 0 && target >= 0) {
            mind.routeRequest = new PathRequest(grid, start, target, wolf.config().pathMaxExpansions);
            return;
        }
        mind.routeRequest = null;
        String missing = start < 0 ? "the wolf" : slotName + " " + fmt(goal);
        mind.routeEnds.put(slotName, mind.routeNote = "no wolf cell near " + missing);
    }

    private static boolean strayed(WalkGrid grid, WolfMind mind, Vector3d pos) {
        if (mind.routeCells == null) return false;
        int index = Math.min(mind.routeIndex, mind.routeCells.length - 1);
        double[] c = grid.center(mind.routeCells[index]);
        return Math.hypot(c[0] - pos.x, c[2] - pos.z) > STRAY_FLAT || Math.abs(c[1] - pos.y) > STRAY_HEIGHT;
    }

    private static boolean crouchedAt(WalkGrid grid, int[] cells, int i) {
        WalkGrid.Edge in = i > 0 ? grid.edge(cells[i - 1], cells[i]) : null;
        WalkGrid.Edge out = i + 1 < cells.length ? grid.edge(cells[i], cells[i + 1]) : null;
        return grid.crouchOnly(cells[i]) || (in != null && in.crouch()) || (out != null && out.crouch());
    }

    private int nearestAhead(WalkGrid grid, int[] cells, int from, Vector3d pos) {
        int passed = -1;
        int last = Math.min(cells.length - 1, from + lookahead + 2);
        for (int k = from; k <= last; k++) {
            double[] c = grid.center(cells[k]);
            boolean reached = Math.hypot(c[0] - pos.x, c[2] - pos.z) <= waypointRadius && Math.abs(c[1] - pos.y) <= 1;
            if (reached) passed = k;
        }
        return passed < 0 ? from : Math.min(cells.length - 1, passed + 1);
    }

    private static boolean hasDoor(WalkGrid grid, int cell) {
        return grid.hasDoor(grid.x(cell), grid.y(cell), grid.z(cell));
    }

    private static String fmt(Vector3d v) {
        return String.format("%.0f %.0f %.0f", v.x, v.y, v.z);
    }

    @Override
    public InfoProvider getSensorInfo() {
        return waypoint;
    }
}
