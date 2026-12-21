package com.sene.vitor.npcailab.werewolf;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.sene.vitor.npcailab.nav.PathRequest;
import com.sene.vitor.npcailab.werewolf.components.builders.BuilderSensorWolfSight;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;

/**
 * One wolf's state: sight meters, routes, searches, suspicion and kill stats.
 * Kept in a static map by entity ref so sensors, actions, the tick and the debug draw share it.
 * Meters drain only after a short grace since the last feed, so a one-tick gap in sight does not
 * reset them.
 */
public final class WolfMind {

    private static final Map<Ref<EntityStore>, WolfMind> MINDS = new ConcurrentHashMap<>();

    public static WolfMind of(Ref<EntityStore> wolf) {
        return MINDS.computeIfAbsent(wolf, WolfMind::new);
    }

    public static Map<Ref<EntityStore>, WolfMind> all() {
        MINDS.keySet().removeIf(r -> !r.isValid());
        return MINDS;
    }

    public static void forget(Ref<EntityStore> wolf) {
        MINDS.remove(wolf);
    }

    public final Ref<EntityStore> ref;

    WolfMind(Ref<EntityStore> ref) {
        this.ref = ref;
    }


    public double focused, main, peripheral;
    public String inCone = "";
    public BuilderSensorWolfSight.Cones cones;
    public Vector3d rayFrom, rayTo;
    public boolean rayClear;
    public long sightUpdatedNanos;
    public long sightLogMillis;
    public boolean sightEvaluated;
    public Vector3d lastSeen;
    public long lastSeenMillis;
    public int light;
    public boolean torch;


    private final Map<String, double[]> meters = new HashMap<>();
    private static final double GRACE_SECONDS = 0.15;

    public double meter(String name) {
        double[] m = meters.get(name);
        if (m == null) return 0;
        long now = System.nanoTime();
        double since = Math.max(m[2] + GRACE_SECONDS * 1e9, m[3]);
        if (now > since) {
            m[0] = Math.max(0, m[0] - m[1] * (now - since) / 1e9);
            m[3] = now;
        }
        return m[0];
    }

    public void feed(String name, double perSecond, double drain, double dt) {
        double v = meter(name);
        double[] m = meters.computeIfAbsent(name, k -> new double[4]);
        long now = System.nanoTime();
        m[0] = Math.min(1, v + perSecond * dt);
        m[1] = drain;
        m[2] = now;
        m[3] = now;
    }

    public String meters() {
        StringBuilder b = new StringBuilder();
        for (String k : new TreeSet<>(meters.keySet())) b.append(String.format(" %s %.2f", k, meter(k)));
        return b.length() == 0 ? " -" : b.toString();
    }

    public double seenMeter() {
        double front = Math.max(meter("Focused"), meter("Main"));
        double side = Math.max(meter("Peripheral"), meter("Close"));
        return Math.max(front, side);
    }

    public double strongest() {
        return Math.max(focused, Math.max(main, peripheral));
    }


    public Vector3d sweepCenter;
    public int spotsOpened;
    public Vector3d sweepAt;
    public final List<Vector3d> sweepVisited = new ArrayList<>();

    public boolean foundHidden;
    public double hiddenMeter;
    public int hintTaken;


    public long killNanos;
    public String killZone = "";
    public double killDistance;
    public String killTarget = "";
    public double killTopSpeed;


    public final Map<Integer, Long> searchedRooms = new HashMap<>();
    public final Map<Integer, Long> searchedSpots = new HashMap<>();
    public String searchKind = "";
    public int searchId = -1;
    public Vector3d searchAt;


    public Vector3d routeGoal;
    public PathRequest routeRequest;
    public int[] routeCells;
    public int routeIndex;
    public String routeNote = "";
    public final Map<String, String> routeEnds = new ConcurrentHashMap<>();
    public Vector3d leapFrom;
    public double[] leapTo;
    public long leapStart;
    public double leapSeconds;
    public int breakCell = -1;
    public int breakTried = -1;
    public long breakAt;
    public Vector3d waypoint;
    public int progressIndex = -1;
    public long progressMillis;


    public final Suspicion suspicion = new Suspicion();
    public long suspicionNoiseMillis, lookBackNoiseMillis;
    public long caughtMillis;


    public String state = "", top = "";
    public String note = "";

    public void note(String text) {
        note = text;
    }
}
