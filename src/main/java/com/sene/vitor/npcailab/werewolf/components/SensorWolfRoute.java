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
import com.sene.vitor.npcailab.nav.PathRequest;
import com.sene.vitor.npcailab.nav.WalkGrid;
import com.sene.vitor.npcailab.werewolf.Werewolf;
import com.sene.vitor.npcailab.werewolf.WolfMind;
import com.sene.vitor.npcailab.werewolf.components.builders.BuilderSensorWolfRoute;
import com.hypixel.hytale.server.core.universe.world.World;
import org.joml.Vector3d;

import javax.annotation.Nonnull;

public class SensorWolfRoute extends SensorBase {

    private final int slot;
    private final int lookahead;
    private final double arrive, waypointRadius, replanDistance;
    private final long stuckMillis;
    private final boolean autoCrouch, openDoors;
    private final String slotName;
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
    public boolean matches(@Nonnull Ref<EntityStore> ref, @Nonnull ExecutionSupport support, double dt, @Nonnull Store<EntityStore> store) {
        waypoint.clear();
        Werewolf wolf = Werewolf.get();
        WalkGrid grid = wolf == null ? null : wolf.nav().grid();
        Vector3d goal = support.getMarkedEntitySupport().getStoredPosition(slot);
        Vector3d pos = WolfSenses.position(store, ref);
        if (!super.matches(ref, support, dt, store) || grid == null || pos == null || goal.equals(Vector3dUtil.MIN) || goal.lengthSquared() == 0) return false;
        WolfMind mind = WolfMind.of(ref);
        if (Math.hypot(goal.x - pos.x, goal.z - pos.z) <= arrive && Math.abs(goal.y - pos.y) < 2.5) {
            if (mind.routeGoal != null) mind.routeEnds.put(slotName, mind.routeNote = "arrived at " + slotName);
            mind.routeGoal = null;
            mind.routeCells = null;
            return false;
        }
        if (mind.leapStart > 0) {
            leap(store, ref, mind, pos, wolf);
            return true;
        }
        if (mind.routeGoal == null || mind.routeGoal.distance(goal) > replanDistance || strayed(grid, mind, pos)) plan(grid, mind, pos, goal, wolf);
        if (mind.routeRequest != null) {
            PathRequest.Status st = mind.routeRequest.step(wolf.config().pathBudgetPerTick);
            if (st == PathRequest.Status.FOUND) {
                PathRequest.Path p = mind.routeRequest.path();
                mind.routeCells = p.cells();
                mind.routeIndex = 0;
                mind.routeNote = String.format("route to %s: %d cells, %d regions, %d nodes%s", slotName, p.cells().length, p.regions().size(),
                        mind.routeRequest.expanded(), p.usedFallback() ? " (fallback A*)" : "");
                mind.routeRequest = null;
            } else if (st == PathRequest.Status.FAILED) {
                mind.routeEnds.put(slotName, mind.routeNote = "no route to " + slotName + " at " + fmt(goal));
                mind.routeRequest = null;
                mind.routeCells = null;
                return false;
            } else {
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
        } else if (now - mind.progressMillis > stuckMillis && startBreak(grid, mind, cells, now, wolf, "stuck at a door")) {
            mind.progressMillis = now;
        } else if (now - mind.progressMillis > stuckMillis) {
            int skip = Math.min(cells.length - 1, mind.routeIndex + wolf.config().unstuckSkipCells);
            if (skip > mind.routeIndex && !WolfSenses.seenByAPlayer(store, grid, pos, wolf.config().unstuckViewDistance)) {
                double[] to = grid.center(cells[skip]);
                if (WolfSenses.moveTo(store, ref, to[0], to[1], to[2])) {
                    wolf.log("unstuck: %.1f %.1f %.1f -> %.1f %.1f %.1f on the way to %s (nobody looking)", pos.x, pos.y, pos.z, to[0], to[1], to[2], slotName);
                    mind.routeIndex = skip;
                    mind.progressIndex = skip;
                    mind.progressMillis = now;
                    return true;
                }
            }
            double[] c = grid.center(cells[mind.routeIndex]);
            mind.routeEnds.put(slotName, mind.routeNote = String.format("stuck at %.0f %.0f %.0f on the way to %s", c[0], c[1], c[2], slotName));
            mind.routeCells = null;
            mind.progressIndex = -1;
            return false;
        }
        int i = mind.routeIndex, end = Math.min(cells.length - 1, i + lookahead);
        WalkGrid.Edge into = i > 0 ? grid.edge(cells[i - 1], cells[i]) : null;
        if (into != null && (into.move() != WalkGrid.Move.WALK || into.crouch())) end = i;
        for (int k = i + 1; k <= end; k++) {
            WalkGrid.Edge e = grid.edge(cells[k - 1], cells[k]);
            if (e == null || e.move() != WalkGrid.Move.WALK || e.crouch()) {
                end = k;
                break;
            }
        }
        double[] c = grid.center(cells[end]);
        mind.waypoint = new Vector3d(c[0], c[1], c[2]);
        waypoint.setTarget(mind.waypoint);
        if (autoCrouch) {
            MovementStatesComponent m = store.getComponent(ref, MovementStatesComponent.getComponentType());
            if (m != null) m.getMovementStates().crouching = crouchedAt(grid, cells, i);
        }
        if (openDoors) for (int k = i; k <= Math.min(cells.length - 1, i + 3); k++) if (hasDoor(grid, cells[k])) wolf.nav().openDoors(store, grid, cells[k]);
        return true;
    }

    private boolean holdForBreakOrLeap(Store<EntityStore> store, Ref<EntityStore> ref, WalkGrid grid, WolfMind mind, int[] cells, Vector3d pos, long now, Werewolf wolf) {
        int i = mind.routeIndex;
        if (mind.breakCell >= 0) {
            if (now < mind.breakAt) {
                hold(pos);
                return true;
            }
            int target = mind.breakCell;
            mind.breakCell = -1;
            mind.progressMillis = now;
            World w = store.getExternalData().getWorld();
            w.execute(() -> wolf.nav().breakCell(store, grid, target, slotName));
            return false;
        }
        if (i <= 0 || i >= cells.length) return false;
        WalkGrid.Edge into = grid.edge(cells[i - 1], cells[i]);
        if (into == null) return false;
        double[] at = grid.center(cells[i - 1]);
        boolean there = Math.hypot(at[0] - pos.x, at[2] - pos.z) <= 0.6 && Math.abs(at[1] - pos.y) <= 1;
        if (!there) return false;
        if (into.move() == WalkGrid.Move.BREAK) return startBreak(grid, mind, cells, now, wolf, "in the way");
        int dy = grid.y(cells[i]) - grid.y(cells[i - 1]);
        var c = wolf.config();
        boolean leap = (into.move() == WalkGrid.Move.JUMP && dy >= c.leapMinUp) || (into.move() == WalkGrid.Move.DROP && -dy >= c.leapMinDrop);
        if (!leap) return false;
        mind.leapFrom = new Vector3d(pos);
        mind.leapTo = grid.center(cells[i]);
        mind.leapStart = now;
        mind.leapSeconds = c.leapSeconds + c.leapSecondsPerBlock * Math.abs(dy);
        WolfSenses.sound(c.leapSound, pos.x, pos.y, pos.z, store);
        wolf.log("leap: %s %d from %.1f %.1f %.1f to %.1f %.1f %.1f", dy > 0 ? "up" : "down", Math.abs(dy), pos.x, pos.y, pos.z, mind.leapTo[0], mind.leapTo[1], mind.leapTo[2]);
        leap(store, ref, mind, pos, wolf);
        return true;
    }

    private boolean startBreak(WalkGrid grid, WolfMind mind, int[] cells, long now, Werewolf wolf, String why) {
        int i = mind.routeIndex;
        if (i <= 0 || i >= cells.length || mind.breakCell >= 0) return false;
        int target = cells[i];
        boolean door = grid.hasDoor(grid.x(target), grid.y(target), grid.z(target)), brk = grid.hasBreakable(grid.x(target), grid.y(target), grid.z(target));
        if ((!door && !brk) || target == mind.breakTried) return false;
        mind.breakCell = mind.breakTried = target;
        mind.breakAt = now + (long) (wolf.config().breakSeconds * 1000);
        wolf.log("break: wind-up at %d %d %d (%s)", grid.x(target), grid.y(target), grid.z(target), why);
        return true;
    }

    private void hold(Vector3d pos) {
        waypoint.setTarget(pos);
    }

    private void leap(Store<EntityStore> store, Ref<EntityStore> ref, WolfMind mind, Vector3d pos, Werewolf wolf) {
        var c = wolf.config();
        double t = ((System.currentTimeMillis() - mind.leapStart) / 1000.0 - c.leapWindUpSeconds) / mind.leapSeconds;
        MovementStatesComponent m = store.getComponent(ref, MovementStatesComponent.getComponentType());
        if (m != null) m.getMovementStates().crouching = t < 0;
        hold(pos);
        if (t < 0) return;
        Vector3d a = mind.leapFrom;
        double[] b = mind.leapTo;
        if (t >= 1) {
            WolfSenses.moveTo(store, ref, b[0], b[1], b[2]);
            mind.leapStart = 0;
            mind.progressMillis = System.currentTimeMillis();
            WolfSenses.sound(c.leapLandSound, b[0], b[1], b[2], store);
            if (!c.leapLandParticle.isBlank()) com.hypixel.hytale.server.core.universe.world.ParticleUtil.spawnParticleEffect(c.leapLandParticle, new Vector3d(b[0], b[1] + 0.1, b[2]), store);
            wolf.log("leap: landed at %.1f %.1f %.1f", b[0], b[1], b[2]);
            return;
        }
        double apex = Math.max(a.y, b[1]) + c.leapArc, cy = 2 * apex - (a.y + b[1]) / 2, u = 1 - t;
        WolfSenses.moveTo(store, ref, a.x + (b[0] - a.x) * t, u * u * a.y + 2 * u * t * cy + t * t * b[1], a.z + (b[2] - a.z) * t);
    }

    private void plan(WalkGrid grid, WolfMind mind, Vector3d pos, Vector3d goal, Werewolf wolf) {
        mind.routeGoal = new Vector3d(goal);
        mind.progressIndex = -1;
        mind.routeCells = null;
        mind.breakTried = -1;
        int s = grid.nearest(pos.x, pos.y, pos.z, 3), t = grid.nearest(goal.x, goal.y, goal.z, 4);
        mind.routeRequest = s < 0 || t < 0 ? null : new PathRequest(grid, s, t, wolf.config().pathMaxExpansions);
        if (mind.routeRequest == null) mind.routeEnds.put(slotName, mind.routeNote = "no wolf cell near " + (s < 0 ? "the wolf" : slotName + " " + fmt(goal)));
    }

    private static boolean strayed(WalkGrid grid, WolfMind mind, Vector3d pos) {
        if (mind.routeCells == null) return false;
        double[] c = grid.center(mind.routeCells[Math.min(mind.routeIndex, mind.routeCells.length - 1)]);
        return Math.hypot(c[0] - pos.x, c[2] - pos.z) > 5 || Math.abs(c[1] - pos.y) > 4;
    }

    private static boolean crouchedAt(WalkGrid grid, int[] cells, int i) {
        WalkGrid.Edge in = i > 0 ? grid.edge(cells[i - 1], cells[i]) : null, out = i + 1 < cells.length ? grid.edge(cells[i], cells[i + 1]) : null;
        return grid.crouchOnly(cells[i]) || (in != null && in.crouch()) || (out != null && out.crouch());
    }

    private int nearestAhead(WalkGrid grid, int[] cells, int from, Vector3d pos) {
        int passed = -1;
        for (int k = from; k <= Math.min(cells.length - 1, from + lookahead + 2); k++) {
            double[] c = grid.center(cells[k]);
            if (Math.hypot(c[0] - pos.x, c[2] - pos.z) <= waypointRadius && Math.abs(c[1] - pos.y) <= 1) passed = k;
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
