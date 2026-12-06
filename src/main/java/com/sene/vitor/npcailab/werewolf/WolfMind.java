package com.sene.vitor.npcailab.werewolf;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.sene.vitor.npcailab.nav.PathRequest;
import org.joml.Vector3d;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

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
    public com.sene.vitor.npcailab.werewolf.components.builders.BuilderSensorWolfSight.Cones cones;
    public Vector3d rayFrom, rayTo;
    public boolean rayClear;
    public long sightUpdatedNanos;
    public long sightLogMillis;
    public boolean sightEvaluated;
    public Vector3d lastSeen;
    public long lastSeenMillis;
    public int light;
    public boolean torch;

    public double meter(String name) {
        return switch (name) {
            case "Focused" -> focused;
            case "Main" -> main;
            case "Peripheral" -> peripheral;
            default -> 0;
        };
    }

    public double strongest() {
        return Math.max(focused, Math.max(main, peripheral));
    }


    public boolean foundHidden;
    public double hiddenMeter;
    public int hintTaken;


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
    public Vector3d waypoint;
    public int progressIndex = -1;
    public long progressMillis;


    public String state = "";
    public String note = "";

    public void note(String text) {
        note = text;
    }
}
