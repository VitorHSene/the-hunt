package com.sene.vitor.npcailab.novelty;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.joml.Vector3d;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

public final class NoveltyMemory {

    public record NovelThing(long key, Vector3d position, String blockId, boolean fearful, long placedAtMillis) {}

    public static final class Acquaintance {
        public final Map<Long, Long> noticedAtMillis = new HashMap<>();
        public final Set<Long> inspected = new HashSet<>();
        public long inspectStartMillis;
    }

    private static final Map<String, List<NovelThing>> THINGS = new ConcurrentHashMap<>();
    private static final Map<Ref<EntityStore>, Acquaintance> ACQUAINTANCES = new ConcurrentHashMap<>();

    private NoveltyMemory() {}

    public static long key(int x, int y, int z) {
        return ((long) x & 0x3FFFFFF) << 38 | ((long) z & 0x3FFFFFF) << 12 | (y & 0xFFF);
    }

    public static void add(String world, int x, int y, int z, String blockId, boolean fearful) {
        long key = key(x, y, z);
        List<NovelThing> list = THINGS.computeIfAbsent(world, w -> new CopyOnWriteArrayList<>());
        list.removeIf(t -> t.key() == key);
        list.add(new NovelThing(key, new Vector3d(x + 0.5, y, z + 0.5), blockId, fearful, System.currentTimeMillis()));
    }

    public static void remove(String world, long key) {
        List<NovelThing> list = THINGS.get(world);
        if (list != null) list.removeIf(t -> t.key() == key);
    }

    public static List<NovelThing> fresh(String world, double maxAgeSeconds) {
        List<NovelThing> list = THINGS.get(world);
        if (list == null) return List.of();
        long cutoff = System.currentTimeMillis() - (long) (maxAgeSeconds * 1000);
        list.removeIf(t -> t.placedAtMillis() < cutoff);
        return list;
    }

    public static Acquaintance of(Ref<EntityStore> npc) {
        if (ACQUAINTANCES.size() > 256) ACQUAINTANCES.keySet().removeIf(r -> !r.isValid());
        return ACQUAINTANCES.computeIfAbsent(npc, r -> new Acquaintance());
    }
}
