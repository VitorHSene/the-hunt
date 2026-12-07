package com.sene.vitor.npcailab.werewolf.components;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.npc.components.NPCComponent;
import com.hypixel.hytale.server.npc.corecomponents.EntityFilterBase;
import com.hypixel.hytale.server.npc.instructions.ExecutionSupport;
import com.sene.vitor.npcailab.Perf;
import com.sene.vitor.npcailab.survival.MapLayout;
import com.sene.vitor.npcailab.survival.Survival;

import javax.annotation.Nonnull;
import java.util.List;
import java.util.UUID;

public class EntityFilterWolfHidden extends EntityFilterBase {

    private final List<String> kinds;

    public EntityFilterWolfHidden(List<String> kinds) {
        this.kinds = kinds;
    }

    public static final String TEST_ROLE = "Werewolf_Test_Prey_Hidden";

    @Override
    public boolean matchesEntity(@Nonnull Ref<EntityStore> ref, @Nonnull Ref<EntityStore> target,
            @Nonnull ExecutionSupport support, @Nonnull Store<EntityStore> store) {
        long started = Perf.start();
        boolean result = evaluate(ref, target, support, store);
        Perf.stop("WolfHiddenFilter", started);
        return result;
    }

    private boolean evaluate(@Nonnull Ref<EntityStore> ref, @Nonnull Ref<EntityStore> target,
            @Nonnull ExecutionSupport support, @Nonnull Store<EntityStore> store) {
        if (!isHidden(store, target)) return false;
        if (kinds.isEmpty()) return true;
        UUID uuid = WolfSenses.uuid(store, target);
        MapLayout.Spot spot = uuid == null ? null : Survival.hideSpot(uuid);
        return spot == null || kinds.contains(spot.kind);
    }

    public static boolean isHidden(Store<EntityStore> store, Ref<EntityStore> target) {
        UUID uuid = WolfSenses.uuid(store, target);
        if (uuid != null) return Survival.isHidden(uuid);
        NPCComponent npc = store.getComponent(target, NPCComponent.getComponentType());
        return npc != null && npc.getRoleName().equals(TEST_ROLE);
    }

    @Override
    public int cost() {
        return LOW_COST;
    }
}
