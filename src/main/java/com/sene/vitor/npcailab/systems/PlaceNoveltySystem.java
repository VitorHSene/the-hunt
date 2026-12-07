package com.sene.vitor.npcailab.systems;

import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.EntityEventSystem;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.event.events.ecs.PlaceBlockEvent;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.sene.vitor.npcailab.config.SensesConfig;
import com.sene.vitor.npcailab.hearing.Hearing;
import com.sene.vitor.npcailab.novelty.NoveltyMemory;
import org.joml.Vector3i;

import javax.annotation.Nonnull;

public final class PlaceNoveltySystem extends EntityEventSystem<EntityStore, PlaceBlockEvent> {

    private final Hearing senses;

    public PlaceNoveltySystem(Hearing senses) {
        super(PlaceBlockEvent.class);
        this.senses = senses;
    }

    @Override
    public Query<EntityStore> getQuery() {
        return Query.and(Player.getComponentType());
    }

    @Override
    public void handle(int index, @Nonnull ArchetypeChunk<EntityStore> chunk, @Nonnull Store<EntityStore> store,
                       @Nonnull CommandBuffer<EntityStore> commandBuffer, @Nonnull PlaceBlockEvent event) {
        Vector3i at = event.getTargetBlock();
        if (at == null || event.isCancelled()) return;
        ItemStack item = event.getItemInHand();
        String blockId = item == null ? null : item.getBlockKey();
        if (blockId == null) blockId = item == null ? "" : item.getItemId();
        SensesConfig config = senses.config();
        boolean fearful = SensesConfig.matchesAny(blockId, config.fearBlocks);
        String world = store.getExternalData().getWorld().getName();
        NoveltyMemory.add(world, at.x, at.y, at.z, blockId, fearful);
        if (config.debug) {
            senses.log("[NpcAiLab] novelty: placed %s at %d %d %d in %s (feared: %s)", blockId, at.x, at.y, at.z,
                    world, fearful);
        }
    }
}
