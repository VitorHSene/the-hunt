package com.sene.vitor.npcailab.scent;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.joml.Vector3d;

import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;

public final class ScentTrails {

    public record ScentPoint(Vector3d position, long laidAtMillis) {}

    private static final Map<String, Deque<ScentPoint>> TRAILS = new ConcurrentHashMap<>();
    private static final Map<Ref<EntityStore>, Long> FOLLOWED_UP_TO = new ConcurrentHashMap<>();

    private ScentTrails() {}

    public static void lay(String world, Vector3d position) {
        TRAILS.computeIfAbsent(world, w -> new ConcurrentLinkedDeque<>()).addLast(new ScentPoint(position,
                System.currentTimeMillis()));
    }

    public static Iterable<ScentPoint> fresh(String world, double lifetimeSeconds) {
        Deque<ScentPoint> trail = TRAILS.get(world);
        if (trail == null) return List.of();
        long cutoff = System.currentTimeMillis() - (long) (lifetimeSeconds * 1000);
        while (!trail.isEmpty() && trail.peekFirst().laidAtMillis() < cutoff) trail.pollFirst();
        return trail;
    }

    public static long followedUpTo(Ref<EntityStore> npc) {
        return FOLLOWED_UP_TO.getOrDefault(npc, 0L);
    }

    public static void reached(Ref<EntityStore> npc, long laidAtMillis) {
        if (FOLLOWED_UP_TO.size() > 256) FOLLOWED_UP_TO.keySet().removeIf(r -> !r.isValid());
        FOLLOWED_UP_TO.put(npc, laidAtMillis);
    }
}
