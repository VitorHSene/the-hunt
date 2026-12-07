package com.sene.vitor.npcailab.systems;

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
import com.hypixel.hytale.component.system.EntityEventSystem;
import com.hypixel.hytale.protocol.BlockSoundEvent;
import com.hypixel.hytale.server.core.asset.type.blocksound.config.BlockSoundSet;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.asset.type.soundevent.config.SoundEvent;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.event.events.ecs.BreakBlockEvent;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.joml.Vector3d;
import org.joml.Vector3i;

import javax.annotation.Nonnull;

public final class BreakNoiseSystem extends EntityEventSystem<EntityStore, BreakBlockEvent> {

    private final Hearing hearing;

    public BreakNoiseSystem(Hearing hearing) {
        super(BreakBlockEvent.class);
        this.hearing = hearing;
    }

    @Override
    public Query<EntityStore> getQuery() {
        return Query.and(Player.getComponentType());
    }

    @Override
    public void handle(int index, @Nonnull ArchetypeChunk<EntityStore> chunk, @Nonnull Store<EntityStore> store,
                       @Nonnull CommandBuffer<EntityStore> commandBuffer, @Nonnull BreakBlockEvent event) {
        Vector3i at = event.getTargetBlock();
        if (at == null || event.isCancelled()) return;
        Ref<EntityStore> breaker = chunk.getReferenceTo(index);
        SensesConfig config = hearing.config();

        double start = config.breakStartDistance, max = config.breakMaxDistance;
        SoundEvent sound = breakSound(event.getBlockType());
        if (sound != null && sound.getMaxDistance() > 0) {
            start = sound.getStartAttenuationDistance();
            max = sound.getMaxDistance();
        }
        Noise noise = new Noise("Break", new Vector3d(at.x + 0.5, at.y + 0.5, at.z + 0.5), start, max, breaker);

        World world = store.getExternalData().getWorld();
        world.execute(() -> {
            hearing.emit(world, noise);
            PlayerRef player = breaker.isValid() ? store.getComponent(breaker, PlayerRef.getComponentType()) : null;
            SurvivalEvents.playerNoise(world.getName(), "Break", noise.position(), noise.maxDistance(),
                    player == null ? null : player.getUuid());
        });
    }

    private static SoundEvent breakSound(BlockType type) {
        if (type == null) return null;
        BlockSoundSet set = BlockSoundSet.getAssetMap().getAsset(type.getBlockSoundSetIndex());
        if (set == null) return null;
        int soundIndex = set.getSoundEventIndices().getOrDefault(BlockSoundEvent.Break, -1);
        return soundIndex < 0 ? null : SoundEvent.getAssetMap().getAsset(soundIndex);
    }
}
