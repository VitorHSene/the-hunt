package com.sene.vitor.npcailab.werewolf.debug;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.HytaleServer;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.npc.components.NPCComponent;
import com.hypixel.hytale.server.npc.role.support.StateSupport;
import com.sene.vitor.npcailab.nav.RoomGraph;
import com.sene.vitor.npcailab.nav.WalkGrid;
import com.sene.vitor.npcailab.survival.Survival;
import com.sene.vitor.npcailab.werewolf.Werewolf;
import com.sene.vitor.npcailab.werewolf.WolfMind;
import org.joml.Vector3d;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

final class NavTour {

    private static final long TICK_MS = 250, STALL_MS = 12_000, GOAL_MS = 120_000;

    private final Werewolf wolf;
    private ScheduledFuture<?> clock;
    private List<double[]> goals = List.of();
    private int index, arrived;
    private final List<String> stuck = new ArrayList<>();
    private long goalStart, movedAt;
    private Vector3d lastPos;
    private int[] lastRoute;
    private boolean taken;
    private int lastRouteIndex;

    NavTour(Werewolf wolf) {
        this.wolf = wolf;
    }

    String start(Store<EntityStore> store, int from) {
        stop();
        Ref<EntityStore> ref = wolf.wolf();
        WalkGrid g = wolf.nav().grid();
        Vector3d at = ref == null ? null : Werewolf.position(store, ref);
        if (g == null || at == null) return "tour: needs a wolf and a walk grid (sv wolf spawn)";
        int here = g.nearest(at.x, at.y, at.z, 3);
        if (here < 0) return "tour: the wolf is not on a wolf cell";
        BitSet seen = new BitSet();
        ArrayDeque<Integer> q = new ArrayDeque<>(List.of(here));
        seen.set(here);
        while (!q.isEmpty()) for (WalkGrid.Edge e : g.edges(q.poll())) if (!seen.get(e.to())) {
            seen.set(e.to());
            q.add(e.to());
        }
        List<double[]> rooms = new ArrayList<>();
        RoomGraph r = g.rooms();
        for (int i = 0; i < r.size(); i++) {
            RoomGraph.Region reg = r.region(i);
            if (!reg.doorway() && seen.get(reg.cell())) rooms.add(g.center(reg.cell()));
        }
        List<double[]> order = new ArrayList<>();
        double[] cur = {at.x, at.y, at.z};
        while (!rooms.isEmpty()) {
            double[] c = cur;
            double[] next = rooms.stream().min((a, b) -> Double.compare(d2(a, c), d2(b, c))).orElseThrow();
            rooms.remove(next);
            order.add(next);
            cur = next;
        }
        goals = order;
        index = Math.max(0, Math.min(from, goals.size()));
        arrived = 0;
        stuck.clear();
        clock = HytaleServer.get().getTaskScheduler().scheduleAtFixedRate(() -> {
            World w = Survival.world();
            if (w != null) w.execute(this::tick);
        }, TICK_MS, TICK_MS, TimeUnit.MILLISECONDS);
        next(store);
        return String.format("tour: %d rooms, starting at %d (unstuckSkipCells=%d)", goals.size(), index,
                wolf.config().unstuckSkipCells);
    }

    void stop() {
        if (clock != null) clock.cancel(false);
        clock = null;
    }

    private static double d2(double[] a, double[] b) {
        return (a[0] - b[0]) * (a[0] - b[0]) + 4 * (a[1] - b[1]) * (a[1] - b[1]) + (a[2] - b[2]) * (a[2] - b[2]);
    }

    private void next(Store<EntityStore> store) {
        if (index >= goals.size()) {
            stop();
            wolf.log("tour: done, %d goals, %d arrived, %d stuck or failed%s", goals.size(), arrived, stuck.size(),
                    stuck.isEmpty() ? "" : ":");
            stuck.forEach(s -> wolf.log("tour:   %s", s));
            return;
        }
        Ref<EntityStore> ref = wolf.wolf();
        if (ref == null) {
            stop();
            wolf.log("tour: the wolf is gone, stopped at goal %d", index);
            return;
        }
        WolfMind m = WolfMind.of(ref);
        m.routeNote = "";
        m.routeEnds.remove("Hunt");
        lastRoute = null;
        taken = false;
        toPatrol(store, ref);
        double[] g = goals.get(index);
        wolf.director().order(new Vector3d(g[0], g[1], g[2]));
        goalStart = movedAt = System.currentTimeMillis();
        lastPos = Werewolf.position(store, ref);
    }

    private void toPatrol(Store<EntityStore> store, Ref<EntityStore> ref) {
        StateSupport s = store.getComponent(ref, StateSupport.getComponentType());
        if (s == null || s.getStateName().startsWith("Patrol")) return;
        try {
            s.setState(ref, "Patrol", null, store);
        } catch (RuntimeException e) {
            wolf.warn("tour: could not set Patrol: %s", e);
        }
    }

    private void tick() {
        World w = Survival.world();
        Ref<EntityStore> ref = wolf.wolf();
        WalkGrid grid = wolf.nav().grid();
        if (clock == null || w == null || grid == null) return;
        Store<EntityStore> store = w.getEntityStore().getStore();
        if (ref == null) {
            next(store);
            return;
        }
        WolfMind m = WolfMind.of(ref);
        Vector3d at = Werewolf.position(store, ref);
        if (at == null) return;
        long now = System.currentTimeMillis();
        if (lastPos == null || at.distance(lastPos) > 0.5) {
            lastPos = at;
            movedAt = now;
        }
        String state = Werewolf.stateOf(store, ref);
        boolean hunting = state.startsWith("Hunt");
        if (hunting) taken = true;
        if (hunting && m.routeCells != null) {
            lastRoute = m.routeCells;
            lastRouteIndex = m.routeIndex;
        }
        double[] g = goals.get(index);
        String label = String.format("%d/%d %.1f %.1f %.1f", index + 1, goals.size(), g[0], g[1], g[2]);
        String fail = null, end = m.routeEnds.getOrDefault("Hunt", "");
        boolean there = Math.hypot(at.x - g[0], at.z - g[2]) <= 1.5 && Math.abs(at.y - g[1]) < 2.5;
        if (there || end.startsWith("arrived")) {
            arrived++;
            wolf.log("tour: %s arrived in %.0fs", label, (now - goalStart) / 1000.0);
        } else if (!end.isEmpty()) fail = end;
        else if (taken && !hunting) fail = "left Hunt for " + state;
        else if (!taken && now - goalStart > 5000) fail = "order not taken (state " + state + ")";
        else if (now - movedAt > STALL_MS) fail = "no movement for " + STALL_MS / 1000 + "s (state " + state + ", " + m.routeNote + ")";
        else if (now - goalStart > GOAL_MS) fail = "timed out (state " + state + ")";
        else return;
        if (fail != null) {
            String line = String.format("%s: %s; wolf at %.1f %.1f %.1f; %s", label, fail, at.x, at.y, at.z,
                    where(w, grid, at));
            stuck.add(line);
            wolf.log("tour: STUCK %s", line);
            moveTo(store, ref, g);
        }
        index++;
        next(store);
    }

    private static void moveTo(Store<EntityStore> store, Ref<EntityStore> ref, double[] g) {
        var npc = store.getComponent(ref, NPCComponent.getComponentType());
        if (npc != null) npc.moveTo(ref, g[0], g[1], g[2], store);
    }

    private String where(World w, WalkGrid grid, Vector3d at) {
        int[] r = lastRoute;
        if (r == null || r.length == 0) return "no route";
        int i = Math.min(lastRouteIndex, r.length - 1), a = r[Math.max(0, i - 1)], b = r[i];
        WalkGrid.Edge e = grid.edge(a, b);
        return String.format("move %s from %s to %s", e == null ? "?" : e.move(), cell(w, grid, a), cell(w, grid, b));
    }

    private static String cell(World w, WalkGrid g, int c) {
        int x = g.x(c), y = g.y(c), z = g.z(c);
        return String.format("%d %d %d [%s / %s / %s / %s]", x, y, z, name(w, x, y - 1, z), name(w, x, y, z),
                name(w, x, y + 1, z), name(w, x, y + 2, z));
    }

    private static String name(World w, int x, int y, int z) {
        Ref<ChunkStore> section = w.getChunkStore().getChunkSectionReferenceAtBlock(x, y, z);
        BlockSection s = section == null || !section.isValid() ? null : w.getChunkStore().getStore().getComponent(section, BlockSection.getComponentType());
        if (s == null) return "?";
        BlockType t = BlockType.getAssetMap().getAsset(s.get(x, y, z));
        return t == null ? "air" : t.getId() + (s.getFiller(x, y, z) != 0 ? "(filler)" : "");
    }
}
