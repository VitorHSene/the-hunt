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
        if (mind.routeIndex != mind.progressIndex) {
            mind.progressIndex = mind.routeIndex;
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

    private void plan(WalkGrid grid, WolfMind mind, Vector3d pos, Vector3d goal, Werewolf wolf) {
        mind.routeGoal = new Vector3d(goal);
        mind.progressIndex = -1;
        mind.routeCells = null;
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
