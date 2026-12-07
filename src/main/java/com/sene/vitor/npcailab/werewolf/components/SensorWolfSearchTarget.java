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
import com.sene.vitor.npcailab.nav.RoomGraph;
import com.sene.vitor.npcailab.nav.WalkGrid;
import com.sene.vitor.npcailab.survival.MapLayout;
import com.sene.vitor.npcailab.survival.Survival;
import com.sene.vitor.npcailab.werewolf.Werewolf;
import com.sene.vitor.npcailab.werewolf.WolfMind;
import com.sene.vitor.npcailab.werewolf.components.builders.BuilderSensorWolfSearchTarget;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ThreadLocalRandom;
import javax.annotation.Nonnull;

public class SensorWolfSearchTarget extends SensorBase {

    private final boolean rooms;
    private final double revisit, radius, recheck;
    private final int choices, minRoomCells, centerSlot;
    private final PositionProvider target = new PositionProvider();

    public SensorWolfSearchTarget(@Nonnull BuilderSensorWolfSearchTarget b, @Nonnull BuilderSupport s) {
        super(b);
        rooms = b.getKind(s).equalsIgnoreCase("Room");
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
        target.clear();
        Werewolf wolf = Werewolf.get();
        WalkGrid grid = wolf == null ? null : wolf.nav().grid();
        Vector3d me = WolfSenses.position(store, ref);
        if (!super.matches(ref, support, dt, store) || grid == null || me == null) return false;
        WolfMind mind = WolfMind.of(ref);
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
                    && g.regionOf(from) != r.id() && fresh(mind.searchedRooms, r.id())) open.add(r);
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
