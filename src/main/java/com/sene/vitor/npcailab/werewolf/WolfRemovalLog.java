package com.sene.vitor.npcailab.werewolf;

import com.hypixel.hytale.component.AddReason;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.RemoveReason;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.RefSystem;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.npc.components.NPCComponent;
import org.joml.Vector3d;

import javax.annotation.Nonnull;

final class WolfRemovalLog extends RefSystem<EntityStore> {

    private final Werewolf wolf;

    WolfRemovalLog(Werewolf wolf) {
        this.wolf = wolf;
    }

    @Override
    public Query<EntityStore> getQuery() {
        return NPCComponent.getComponentType();
    }

    @Override
    public void onEntityAdded(@Nonnull Ref<EntityStore> ref, @Nonnull AddReason reason,
            @Nonnull Store<EntityStore> store, @Nonnull CommandBuffer<EntityStore> buffer) {
        if (reason != AddReason.LOAD || wolf.isWolf(ref)) return;
        NPCComponent npc = store.getComponent(ref, NPCComponent.getComponentType());
        if (npc == null || !wolf.config().role.equals(npc.getRoleName())) return;
        buffer.removeEntity(ref, RemoveReason.REMOVE);
        wolf.log("removed a stray %s that a chunk loaded back", npc.getRoleName());
    }

    @Override
    public void onEntityRemove(@Nonnull Ref<EntityStore> ref, @Nonnull RemoveReason reason,
            @Nonnull Store<EntityStore> store, @Nonnull CommandBuffer<EntityStore> buffer) {
        if (!wolf.isWolf(ref)) return;
        Vector3d at = Werewolf.position(store, ref);
        wolf.log("the wolf left the world: %s at %s", reason,
                at == null ? "?" : String.format("%.1f %.1f %.1f", at.x, at.y, at.z));
    }
}
