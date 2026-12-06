package com.sene.vitor.npcailab.survival;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.joml.Vector3d;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public record Directive(Mode mode, Vector3d target, Ref<EntityStore> entity) {

    public enum Mode { Roam, Investigate, Track, Stalk, Chase, Pursue, Search, CheckHide, Fear, Circle }

    private static final Map<Ref<EntityStore>, Directive> CURRENT = new ConcurrentHashMap<>();

    public static Directive of(Ref<EntityStore> npc) {
        return CURRENT.get(npc);
    }

    public static void set(Ref<EntityStore> npc, Directive directive) {
        CURRENT.put(npc, directive);
    }

    public static void clear(Ref<EntityStore> npc) {
        CURRENT.remove(npc);
    }
}
