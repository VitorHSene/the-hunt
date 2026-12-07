package com.sene.vitor.npcailab.systems;

import com.sene.vitor.npcailab.Perf;
import com.sene.vitor.npcailab.config.SensesConfig;
import com.sene.vitor.npcailab.hearing.Hearing;
import com.sene.vitor.npcailab.hearing.Noise;
import com.sene.vitor.npcailab.survival.SurvivalEvents;
import com.hypixel.hytale.server.core.universe.PlayerRef;

import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.tick.EntityTickingSystem;
import com.hypixel.hytale.protocol.MovementStates;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.entity.movement.MovementStatesComponent;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.joml.Vector3d;

import javax.annotation.Nonnull;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class MovementNoiseSystem extends EntityTickingSystem<EntityStore> {

    private static final class Tracked {
        double x, z, sinceStep;
        boolean onGround = true, jumping;
        boolean fallingFar;
    }

    private final Hearing hearing;
    private final Map<Ref<EntityStore>, Tracked> tracked = new ConcurrentHashMap<>();
    private Query<EntityStore> query;

    public MovementNoiseSystem(Hearing hearing) {
        this.hearing = hearing;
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
        Perf.stop("MovementNoise", started);
    }

    private void tickEntity(float dt, int index, @Nonnull ArchetypeChunk<EntityStore> chunk, @Nonnull Store<EntityStore> store,
                     @Nonnull CommandBuffer<EntityStore> commandBuffer) {
        Ref<EntityStore> ref = chunk.getReferenceTo(index);
        MovementStatesComponent movement = chunk.getComponent(index, MovementStatesComponent.getComponentType());
        TransformComponent transform = chunk.getComponent(index, TransformComponent.getComponentType());
        if (movement == null || transform == null) return;
        MovementStates s = movement.getMovementStates();
        Vector3d pos = transform.getPosition();
        SensesConfig config = hearing.config();

        if (tracked.size() > 64) tracked.keySet().removeIf(r -> !r.isValid());
        Tracked t = tracked.get(ref);
        if (t == null) {
            t = new Tracked();
            t.x = pos.x;
            t.z = pos.z;
            tracked.put(ref, t);
            return;
        }

        double moved = Math.hypot(pos.x - t.x, pos.z - t.z);
        t.x = pos.x;
        t.z = pos.z;

        if (s.jumping && !t.jumping && config.jumpDistance > 0) {
            emit(store, ref, "Jump", pos, config.jumpDistance);
        }
        t.jumping = s.jumping;

        if (s.fallingFar) t.fallingFar = true;
        if (s.onGround && !t.onGround) {
            double range = t.fallingFar ? config.hardLandDistance : config.landDistance;
            if (range > 0) emit(store, ref, "Land", pos, range);
            t.fallingFar = false;
            t.sinceStep = 0;
        }
        t.onGround = s.onGround;

        if (!s.onGround || s.crouching || s.forcedCrouching || s.swimming || s.inFluid) {
            t.sinceStep = 0;
            return;
        }
        double range = s.sprinting ? config.sprintStepDistance : s.running ? config.runStepDistance : config.walkStepDistance;
        if (range <= 0) return;
        t.sinceStep += moved;
        if (t.sinceStep >= config.stepEveryBlocks) {
            t.sinceStep = 0;
            emit(store, ref, s.sprinting ? "Sprint" : s.running ? "Run" : "Walk", pos, range);
        }
    }

    private void emit(Store<EntityStore> store, Ref<EntityStore> source, String kind, Vector3d feet,
            double maxDistance) {
        Noise noise = new Noise(kind, new Vector3d(feet.x, feet.y + 0.1, feet.z),
                Math.min(hearing.config().stepStartDistance, maxDistance), maxDistance, source);
        World world = store.getExternalData().getWorld();
        world.execute(() -> {
            hearing.emit(world, noise);
            PlayerRef player = source.isValid() ? store.getComponent(source, PlayerRef.getComponentType()) : null;
            SurvivalEvents.playerNoise(world.getName(), kind, noise.position(), maxDistance,
                    player == null ? null : player.getUuid());
        });
    }
}
