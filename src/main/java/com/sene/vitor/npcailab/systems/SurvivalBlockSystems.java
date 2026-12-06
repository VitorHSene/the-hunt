package com.sene.vitor.npcailab.systems;

import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.EntityEventSystem;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.event.events.ecs.BreakBlockEvent;
import com.hypixel.hytale.server.core.event.events.ecs.UseBlockEvent;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.sene.vitor.npcailab.survival.Survival;
import org.joml.Vector3d;
import org.joml.Vector3i;

import javax.annotation.Nonnull;

public final class SurvivalBlockSystems {

    private SurvivalBlockSystems() {}

    public static final class Use extends EntityEventSystem<EntityStore, UseBlockEvent.Post> {

        private final Survival survival;

        public Use(Survival survival) {
            super(UseBlockEvent.Post.class);
            this.survival = survival;
        }

        @Override
        public Query<EntityStore> getQuery() {
            return Query.and(Player.getComponentType());
        }

        @Override
        public void handle(int index, @Nonnull ArchetypeChunk<EntityStore> chunk, @Nonnull Store<EntityStore> store,
                           @Nonnull CommandBuffer<EntityStore> commandBuffer, @Nonnull UseBlockEvent.Post event) {
            forward(survival, store, chunk.getReferenceTo(index), event.getTargetBlock(), false);
        }
    }

    public static final class Break extends EntityEventSystem<EntityStore, BreakBlockEvent> {

        private final Survival survival;

        public Break(Survival survival) {
            super(BreakBlockEvent.class);
            this.survival = survival;
        }

        @Override
        public Query<EntityStore> getQuery() {
            return Query.and(Player.getComponentType());
        }

        @Override
        public void handle(int index, @Nonnull ArchetypeChunk<EntityStore> chunk, @Nonnull Store<EntityStore> store,
                           @Nonnull CommandBuffer<EntityStore> commandBuffer, @Nonnull BreakBlockEvent event) {
            if (event.isCancelled()) return;
            forward(survival, store, chunk.getReferenceTo(index), event.getTargetBlock(), true);
        }
    }

    private static void forward(Survival survival, Store<EntityStore> store, Ref<EntityStore> who, Vector3i at, boolean broken) {
        if (at == null) return;
        World world = store.getExternalData().getWorld();
        Vector3d center = new Vector3d(at.x + 0.5, at.y + 0.5, at.z + 0.5);
        world.execute(() -> survival.onBlock(world, who, center, broken));
    }
}
