package com.sene.vitor.npcailab.werewolf.components;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.math.vector.Vector3dUtil;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.npc.asset.builder.BuilderSupport;
import com.hypixel.hytale.server.npc.corecomponents.SensorBase;
import com.hypixel.hytale.server.npc.instructions.ExecutionSupport;
import com.hypixel.hytale.server.npc.sensorinfo.InfoProvider;
import com.hypixel.hytale.server.npc.sensorinfo.PositionProvider;
import com.sene.vitor.npcailab.Perf;
import com.sene.vitor.npcailab.nav.RoomGraph;
import com.sene.vitor.npcailab.nav.WalkGrid;
import com.sene.vitor.npcailab.survival.MapLayout;
import com.sene.vitor.npcailab.survival.Survival;
import com.sene.vitor.npcailab.werewolf.Werewolf;
import com.sene.vitor.npcailab.werewolf.WerewolfConfig;
import com.sene.vitor.npcailab.werewolf.WolfMind;
import com.sene.vitor.npcailab.werewolf.director.Director;
import com.sene.vitor.npcailab.werewolf.components.builders.BuilderSensorWolfSearchTarget;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ThreadLocalRandom;
import javax.annotation.Nonnull;

/**
 * Picks where the wolf searches next: a room, a hiding spot, or points along the walls of one room.
 * Only reachable places are picked, and recently searched ones are skipped unless a recheck roll lets
 * them back in. The roll is seeded by the search, so it gives the same answer every tick instead of
 * flickering.
 */
public class SensorWolfSearchTarget extends SensorBase {

    private static final double SWEEP_REACHED = 1.5;
    private static final double SWEEP_SAME_FLOOR = 2;

    private final boolean rooms;
    private final boolean sweep;
    private final double revisit, radius, recheck;
    private final int choices, minRoomCells, centerSlot;
    private final PositionProvider target = new PositionProvider();

    public SensorWolfSearchTarget(@Nonnull BuilderSensorWolfSearchTarget b, @Nonnull BuilderSupport s) {
        super(b);
        rooms = b.getKind(s).equalsIgnoreCase("Room");
        sweep = b.getKind(s).equalsIgnoreCase("Sweep");
        revisit = b.getRevisitSeconds(s);
        radius = b.getRadius(s);
        recheck = b.getRecheck(s);
        choices = b.getChoices(s);
        minRoomCells = b.getMinRoomCells(s);
        centerSlot = b.getCenterSlot(s);
    }

    @Override
    public boolean matches(@Nonnull Ref<EntityStore> ref, @Nonnull ExecutionSupport support, double dt,
            @Nonnull Store<EntityStore> store) {
        long started = Perf.start();
        boolean result = evaluate(ref, support, dt, store);
        Perf.stop("WolfSearchTarget", started);
        return result;
    }

    private boolean evaluate(@Nonnull Ref<EntityStore> ref, @Nonnull ExecutionSupport support, double dt,
            @Nonnull Store<EntityStore> store) {
        target.clear();
        Werewolf wolf = Werewolf.get();
        WalkGrid grid = wolf == null ? null : wolf.nav().grid();
        Vector3d me = WolfSenses.position(store, ref);
        if (!super.matches(ref, support, dt, store) || grid == null || me == null) return false;
        WolfMind mind = WolfMind.of(ref);
        if (sweep) return sweep(grid, mind, me, storedCenter(support, me));
        if (!rooms && mind.spotsOpened >= spotLimit()) return false;
        String kind = rooms ? "Room" : "HideSpot";
        if (!kind.equals(mind.searchKind) || mind.searchAt == null) {
            int from = grid.nearest(me.x, me.y, me.z, 3);
            Vector3d center = centerSlot < 0 ? null : support.getMarkedEntitySupport().getStoredPosition(centerSlot);
            if (center == null || center.equals(Vector3dUtil.MIN) || center.lengthSquared() == 0) center = me;
            if (from < 0 || !(rooms ? pickRoom(grid, mind, me, from) : pickSpot(grid, mind, center,
                    from))) return false;
        }
        target.setTarget(mind.searchAt);
        return true;
    }

    private static boolean guardOk(RoomGraph.Region r) {
        Werewolf w = Werewolf.get();
        return w == null || !Director.guarding(w.config()) || Director.inGuardZone(r, w.config());
    }

    private static int spotLimit() {
        Werewolf w = Werewolf.get();
        return w == null ? Integer.MAX_VALUE : (int) WerewolfConfig.byKeys(w.config().searchSpotsByKeys, Survival.keysFound());
    }

    private Vector3d storedCenter(ExecutionSupport support, Vector3d me) {
        Vector3d center = centerSlot < 0 ? null : support.getMarkedEntitySupport().getStoredPosition(centerSlot);
        boolean unset = center == null || center.equals(Vector3dUtil.MIN) || center.lengthSquared() == 0;
        return unset ? me : center;
    }

    private boolean sweep(WalkGrid grid, WolfMind mind, Vector3d me, Vector3d center) {
        if (mind.sweepCenter == null || mind.sweepCenter.distance(center) > 0.5) {
            mind.sweepCenter = new Vector3d(center);
            mind.sweepVisited.clear();
            mind.sweepAt = null;
            mind.spotsOpened = 0;
        }
        if (mind.sweepAt != null && reached(me, mind.sweepAt)) {
            mind.sweepVisited.add(mind.sweepAt);
            mind.sweepAt = null;
        }
        if (mind.sweepVisited.size() >= choices) return false;
        if (mind.sweepAt == null && !pickSweepPoint(grid, mind, me, center)) return false;
        target.setTarget(mind.sweepAt);
        return true;
    }

    private static boolean reached(Vector3d me, Vector3d at) {
        return Math.hypot(at.x - me.x, at.z - me.z) <= SWEEP_REACHED && Math.abs(at.y - me.y) < SWEEP_SAME_FLOOR;
    }

    private boolean pickSweepPoint(WalkGrid grid, WolfMind mind, Vector3d me, Vector3d center) {
        int centerCell = grid.nearest(center.x, center.y, center.z, 4);
        int room = centerCell < 0 ? -1 : grid.rooms().regionOf(centerCell);
        if (room < 0) return false;
        List<Vector3d> avoid = new ArrayList<>(mind.sweepVisited);
        avoid.add(me);
        Vector3d best = null;
        double bestGap = 0;
        for (int cell : Director.wallCells(room, grid)) {
            double[] p = grid.center(cell);
            Vector3d at = new Vector3d(p[0], p[1], p[2]);
            double gap = Double.MAX_VALUE;
            for (Vector3d a : avoid) gap = Math.min(gap, Math.hypot(at.x - a.x, at.z - a.z));
            if (gap > bestGap) {
                bestGap = gap;
                best = at;
            }
        }
        if (best == null || bestGap < SWEEP_REACHED) return false;
        mind.sweepAt = best;
        Werewolf w = Werewolf.get();
        if (w != null) w.log("sweep: room %d, point %d of %d at %.0f %.0f %.0f", room, mind.sweepVisited.size() + 1, choices,
                best.x, best.y, best.z);
        return true;
    }

    private boolean fresh(Map<Integer, Long> searched, int id) {
        Long at = searched.get(id);
        return at == null || (System.currentTimeMillis() - at) / 1000.0 >= revisit || new Random(at * 31 + id).nextDouble() < recheck;
    }

    private boolean pickRoom(WalkGrid grid, WolfMind mind, Vector3d me, int from) {
        RoomGraph g = grid.rooms();
        List<RoomGraph.Region> open = new ArrayList<>();
        for (int i = 0; i < g.size(); i++) {
            RoomGraph.Region r = g.region(i);
            if (!r.doorway() && r.cells() >= minRoomCells && grid.component(r.cell()) == grid.component(from)
                    && g.regionOf(from) != r.id() && fresh(mind.searchedRooms, r.id()) && guardOk(r)) open.add(r);
        }
        if (open.isEmpty()) return false;
        open.sort(Comparator.comparingDouble(r -> Math.hypot(r.x() - me.x, r.z() - me.z) + 3 * Math.abs(r.y() - me.y)));
        RoomGraph.Region pick = open.get(ThreadLocalRandom.current().nextInt(Math.min(choices, open.size())));
        double[] p = grid.center(pick.cell());
        set(mind, "Room", pick.id(), new Vector3d(p[0], p[1], p[2]),
                String.format("room %d (%d cells)", pick.id(), pick.cells()));
        return true;
    }

    private boolean pickSpot(WalkGrid grid, WolfMind mind, Vector3d me, int from) {
        List<MapLayout.Spot> spots = Survival.layout().spots(MapLayout.Type.hide);
        int best = -1, bestCell = -1;
        double bestD = radius;
        for (int i = 0; i < spots.size(); i++) {
            MapLayout.Spot s = spots.get(i);
            double d = Math.hypot(s.x - me.x, s.z - me.z) + 3 * Math.abs(s.y - me.y);
            if (d > bestD || !fresh(mind.searchedSpots, i)) continue;
            int cell = floorNear(grid, s, from);
            if (cell < 0) continue;
            best = i;
            bestCell = cell;
            bestD = d;
        }
        if (best < 0) return false;
        MapLayout.Spot s = spots.get(best);
        double[] p = grid.center(bestCell);
        set(mind, "HideSpot", best, new Vector3d(p[0], p[1], p[2]),
                String.format("the %s at %.0f %.0f %.0f", s.kind, s.x, s.y, s.z));
        return true;
    }

    private static int floorNear(WalkGrid grid, MapLayout.Spot s, int from) {
        int best = -1, comp = grid.component(from);
        double bestD = 2.2;
        for (int dy = -1; dy <= 0; dy++) for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) {
            int c = grid.cell((int) Math.floor(s.x) + dx, (int) Math.floor(s.y) + dy, (int) Math.floor(s.z) + dz);
            if (c < 0 || !grid.walkable(c) || grid.component(c) != comp) continue;
            double[] p = grid.center(c);
            double d = Math.hypot(p[0] - s.x, p[2] - s.z);
            if (d < bestD) {
                bestD = d;
                best = c;
            }
        }
        return best;
    }

    private static void set(WolfMind mind, String kind, int id, Vector3d at, String what) {
        mind.searchKind = kind;
        mind.searchId = id;
        mind.searchAt = at;
        mind.note("next search: " + what);
        Werewolf w = Werewolf.get();
        if (w != null) w.log("search: next %s", what);
    }

    @Override
    public InfoProvider getSensorInfo() {
        return target;
    }
}
