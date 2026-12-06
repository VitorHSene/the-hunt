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

    public record ScentPoint(Vector3d position, long laidAtMillis, double lifetimeScale) {
        public double ageSeconds(long now) {
            return (now - laidAtMillis) / 1000.0;
        }
    }

    private static final long KEEP_MILLIS = 10 * 60 * 1000;
    private static final Map<String, Deque<ScentPoint>> TRAILS = new ConcurrentHashMap<>();
    private static final Map<Ref<EntityStore>, Long> FOLLOWED_UP_TO = new ConcurrentHashMap<>();

    private ScentTrails() {}

    public static void lay(String world, Vector3d position) {
        lay(world, position, 1);
    }

    public static void lay(String world, Vector3d position, double lifetimeScale) {
        TRAILS.computeIfAbsent(world, w -> new ConcurrentLinkedDeque<>())
                .addLast(new ScentPoint(position, System.currentTimeMillis(), lifetimeScale));
    }

    public static List<ScentPoint> fresh(String world, double lifetimeSeconds) {
        Deque<ScentPoint> trail = TRAILS.get(world);
        if (trail == null) return List.of();
        long now = System.currentTimeMillis();
        while (!trail.isEmpty() && now - trail.peekFirst().laidAtMillis() > KEEP_MILLIS) trail.pollFirst();
        return trail.stream().filter(p -> p.ageSeconds(now) <= lifetimeSeconds * p.lifetimeScale()).toList();
    }

    public static void clear(String world) {
        TRAILS.remove(world);
    }

    public static long followedUpTo(Ref<EntityStore> npc) {
        return FOLLOWED_UP_TO.getOrDefault(npc, 0L);
    }

    public static void reached(Ref<EntityStore> npc, long laidAtMillis) {
        if (FOLLOWED_UP_TO.size() > 256) FOLLOWED_UP_TO.keySet().removeIf(r -> !r.isValid());
        FOLLOWED_UP_TO.put(npc, laidAtMillis);
    }
}
