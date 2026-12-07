package com.sene.vitor.npcailab.systems;

import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.tick.EntityTickingSystem;
import com.hypixel.hytale.protocol.MovementStates;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.entity.movement.MovementStatesComponent;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.sene.vitor.npcailab.Perf;
import com.sene.vitor.npcailab.config.SensesConfig;
import com.sene.vitor.npcailab.hearing.Hearing;
import com.sene.vitor.npcailab.scent.ScentTrails;
import org.joml.Vector3d;

import javax.annotation.Nonnull;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class ScentTrailSystem extends EntityTickingSystem<EntityStore> {

    private static final class Walked {
        double x, z, since;
    }

    private final Hearing senses;
    private final Map<Ref<EntityStore>, Walked> walked = new ConcurrentHashMap<>();
    private Query<EntityStore> query;

    public ScentTrailSystem(Hearing senses) {
        this.senses = senses;
    }

    @Override
    public Query<EntityStore> getQuery() {
        if (query == null) {
            query = Query.and(Player.getComponentType(), MovementStatesComponent.getComponentType(),
                    TransformComponent.getComponentType());
        }
        return query;
    }

    @Override
    public void tick(float dt, int index, @Nonnull ArchetypeChunk<EntityStore> chunk, @Nonnull Store<EntityStore> store,
                     @Nonnull CommandBuffer<EntityStore> commandBuffer) {
        long started = Perf.start();
        tickEntity(dt, index, chunk, store, commandBuffer);
        Perf.stop("ScentTrail", started);
    }

    private void tickEntity(float dt, int index, @Nonnull ArchetypeChunk<EntityStore> chunk, @Nonnull Store<EntityStore> store,
                     @Nonnull CommandBuffer<EntityStore> commandBuffer) {
        SensesConfig config = senses.config();
        if (config.scentEveryBlocks <= 0) return;
        Ref<EntityStore> ref = chunk.getReferenceTo(index);
        Player player = chunk.getComponent(index, Player.getComponentType());
        MovementStatesComponent movement = chunk.getComponent(index, MovementStatesComponent.getComponentType());
        TransformComponent transform = chunk.getComponent(index, TransformComponent.getComponentType());
        if (player == null || movement == null || transform == null) return;
        Vector3d pos = transform.getPosition();

        if (walked.size() > 64) walked.keySet().removeIf(r -> !r.isValid());
        Walked w = walked.computeIfAbsent(ref, r -> {
            Walked fresh = new Walked();
            fresh.x = pos.x;
            fresh.z = pos.z;
            return fresh;
        });
        double moved = Math.hypot(pos.x - w.x, pos.z - w.z);
        w.x = pos.x;
        w.z = pos.z;

        MovementStates s = movement.getMovementStates();
        ItemStack held = player.getInventory() == null ? null : player.getInventory().getItemInHand();
        boolean smelly = held != null && SensesConfig.matchesAny(held.getItemId(), config.scentItems);
        if (!smelly || !s.onGround || s.inFluid || s.swimming) {
            w.since = 0;
            return;
        }
        w.since += moved;
        if (w.since >= config.scentEveryBlocks) {
            w.since = 0;
            ScentTrails.lay(store.getExternalData().getWorld().getName(), new Vector3d(pos));
        }
    }
}
