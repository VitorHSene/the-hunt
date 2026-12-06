package com.sene.vitor.npcailab.hearing;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.joml.Vector3d;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class NoiseMemory {

    public record Heard(String kind, Vector3d estimatedPosition, double uncertainty, double volume, long heardAtMillis) {
        double ageSeconds(long now) {
            return (now - heardAtMillis) / 1000.0;
        }
    }

    private static final Map<Ref<EntityStore>, Heard> HEARD = new ConcurrentHashMap<>();

    private static final Set<Ref<EntityStore>> LISTENERS = ConcurrentHashMap.newKeySet();
    private static final Map<Ref<EntityStore>, Heard> TAKEN = new ConcurrentHashMap<>();

    private NoiseMemory() {}

    public static void listen(Ref<EntityStore> npc) {
        if (LISTENERS.size() > 512) LISTENERS.removeIf(r -> !r.isValid());
        LISTENERS.add(npc);
    }

    public static boolean isListening(Ref<EntityStore> npc) {
        return LISTENERS.contains(npc);
    }

    static void remember(Ref<EntityStore> listener, Heard heard, double forgetSeconds) {
        long now = heard.heardAtMillis();
        HEARD.merge(listener, heard, (old, fresh) ->
                old.ageSeconds(now) > forgetSeconds || fresh.volume() >= old.volume() ? fresh : old);
    }

    public static Heard take(Ref<EntityStore> listener, double minVolume, double maxAgeSeconds) {
        if (!listener.isValid()) {
            HEARD.remove(listener);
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
}
