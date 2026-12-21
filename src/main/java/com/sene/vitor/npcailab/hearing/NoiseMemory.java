package com.sene.vitor.npcailab.hearing;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.joml.Vector3d;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * What each listening NPC last heard, plus a short list of recent sounds.
 * Static and concurrent, so hearing can write while sensors read. A recent louder sound is not
 * replaced by a quieter one until it is old enough, and take keeps the sound in lastTaken so logs can
 * still see what the NPC reacted to.
 */
public final class NoiseMemory {

    public record Heard(String kind, Vector3d estimatedPosition, double uncertainty, double volume,
            long heardAtMillis) {
        double ageSeconds(long now) {
            return (now - heardAtMillis) / 1000.0;
        }
    }

    private static final int RECENT_MAX = 16;

    private static final Map<Ref<EntityStore>, Heard> HEARD = new ConcurrentHashMap<>();
    private static final Map<Ref<EntityStore>, Deque<Heard>> RECENT = new ConcurrentHashMap<>();

    private static final Set<Ref<EntityStore>> LISTENERS = ConcurrentHashMap.newKeySet();
    private static final Map<Ref<EntityStore>, Heard> TAKEN = new ConcurrentHashMap<>();

    private NoiseMemory() {}

    public static void listen(Ref<EntityStore> npc) {
        if (LISTENERS.size() > 512) {
            LISTENERS.removeIf(r -> !r.isValid());
            RECENT.keySet().removeIf(r -> !r.isValid());
        }
        LISTENERS.add(npc);
    }

    public static boolean isListening(Ref<EntityStore> npc) {
        return LISTENERS.contains(npc);
    }

    static void remember(Ref<EntityStore> listener, Heard heard, double forgetSeconds, double holdSeconds) {
        long now = heard.heardAtMillis();
        HEARD.merge(listener, heard, (old, fresh) -> keepOld(old, fresh, now, forgetSeconds,
                holdSeconds) ? old : fresh);
        Deque<Heard> recent = RECENT.computeIfAbsent(listener, k -> new ArrayDeque<>());
        synchronized (recent) {
            recent.addLast(heard);
            while (recent.size() > RECENT_MAX) recent.removeFirst();
        }
    }

    static boolean keepOld(Heard old, Heard fresh, long now, double forgetSeconds, double holdSeconds) {
        double age = old.ageSeconds(now);
        return age <= forgetSeconds && age < holdSeconds && old.volume() > fresh.volume();
    }

    public static Heard take(Ref<EntityStore> listener, double minVolume, double maxAgeSeconds) {
        if (!listener.isValid()) {
            HEARD.remove(listener);
            RECENT.remove(listener);
            return null;
        }
        Heard heard = HEARD.get(listener);
        if (heard == null) return null;
        if (heard.ageSeconds(System.currentTimeMillis()) > maxAgeSeconds) {
            HEARD.remove(listener);
            return null;
        }
        if (heard.volume() < minVolume) return null;
        HEARD.remove(listener);
        TAKEN.put(listener, heard);
        return heard;
    }

    public static Heard peek(Ref<EntityStore> listener) {
        return HEARD.get(listener);
    }

    public static Heard lastTaken(Ref<EntityStore> listener) {
        return TAKEN.get(listener);
    }

    public static List<Heard> recent(Ref<EntityStore> listener, double maxAgeSeconds) {
        Deque<Heard> recent = RECENT.get(listener);
        List<Heard> out = new ArrayList<>();
        if (recent == null) return out;
        long now = System.currentTimeMillis();
        synchronized (recent) {
            for (Heard h : recent) if (h.ageSeconds(now) <= maxAgeSeconds) out.add(h);
        }
        return out;
    }
}
