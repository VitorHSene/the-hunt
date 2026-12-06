package com.sene.vitor.npcailab.hearing;

import com.sene.vitor.npcailab.config.SensesConfig;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.math.iterator.BlockIterator;
import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.protocol.Color;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.asset.type.physicalmaterial.config.PhysicalMaterial;
import com.hypixel.hytale.server.core.modules.entity.EntityModule;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.universe.world.ParticleUtil;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.npc.entities.NPCEntity;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.ToDoubleBiFunction;
import java.util.logging.Level;

public final class Hearing {

    private final HytaleLogger logger;
    private SensesConfig config;
    private final Map<Integer, Double> muffleByBlockId = new HashMap<>();
    private ToDoubleBiFunction<String, Vector3d> floorNoise = (world, at) -> 1;

    public Hearing(HytaleLogger logger, SensesConfig config) {
        this.logger = logger;
        this.config = config;
    }

    public void log(String format, Object... args) {
        logger.at(Level.INFO).log("%s", String.format(format, args));
    }

    public SensesConfig config() {
        return config;
    }

    public void setConfig(SensesConfig config) {
        this.config = config;
    }

    public double floorNoise(String world, Vector3d at) {
        return floorNoise.applyAsDouble(world, at);
    }

    public void setFloorNoise(ToDoubleBiFunction<String, Vector3d> floorNoise) {
        this.floorNoise = floorNoise;
    }

    public void emit(World world, Noise noise) {
        Store<EntityStore> store = world.getEntityStore().getStore();
        List<Ref<EntityStore>> nearby = new ArrayList<>();
        store.getResource(EntityModule.get().getEntitySpatialResourceType())
                .getSpatialStructure().collect(noise.position(), noise.maxDistance(), nearby);

        Set<Ref<EntityStore>> told = new HashSet<>();
        for (Ref<EntityStore> listener : nearby) {
            if (!listener.isValid() || listener.equals(noise.source()) || told.contains(listener) || !NoiseMemory.isListening(listener)) continue;
            NPCEntity npc = store.getComponent(listener, NPCEntity.getComponentType());
            if (npc == null) continue;
            TransformComponent transform = store.getComponent(listener, TransformComponent.getComponentType());
            if (transform == null) continue;

            Vector3d feet = transform.getPosition();
            Vector3d ear = new Vector3d(feet.x, feet.y + config.earHeight, feet.z);
            double distance = noise.position().distance(ear);
            double distanceGain = distanceGain(distance, noise.startDistance(), noise.maxDistance());
            if (distanceGain <= 0) continue;
            double wallGain = wallGain(world, noise.position(), ear);
            double volume = distanceGain * wallGain;
            if (volume < config.minAudible) continue;

            NoiseMemory.remember(listener, new NoiseMemory.Heard(noise.kind(), estimate(noise.position(), volume),
                    uncertainty(volume), volume, System.currentTimeMillis()), config.forgetSeconds);

            if (config.debug) {
                logger.at(Level.INFO).log("[NpcAiLab] hearing: %s at %.0f %.0f %.0f -> %s heard %.2f (distance %.1f, gain %.2f, walls %.2f)",
                        noise.kind(), noise.position().x, noise.position().y, noise.position().z,
                        npc.getRoleName(), volume, distance, distanceGain, wallGain);
                showHeard(store, ear, volume);
            }
            if (volume >= config.packShareMinVolume) tellPack(store, listener, npc, feet, noise, volume, told);
        }
    }

    private void tellPack(Store<EntityStore> store, Ref<EntityStore> listener, NPCEntity npc, Vector3d at, Noise noise,
                          double volume, Set<Ref<EntityStore>> told) {
        if (config.packShareRange <= 0) return;
        double shared = volume * config.packShareFactor;
        List<Ref<EntityStore>> near = new ArrayList<>();
        store.getResource(EntityModule.get().getEntitySpatialResourceType())
                .getSpatialStructure().collect(at, config.packShareRange, near);
        int count = 0;
        for (Ref<EntityStore> mate : near) {
            if (mate.equals(listener) || mate.equals(noise.source()) || !mate.isValid() || !NoiseMemory.isListening(mate) || !told.add(mate)) continue;
            NPCEntity other = store.getComponent(mate, NPCEntity.getComponentType());
            if (other == null || !other.getRoleName().equals(npc.getRoleName())) continue;
            NoiseMemory.remember(mate, new NoiseMemory.Heard(noise.kind(), estimate(noise.position(), shared),
                    uncertainty(shared), shared, System.currentTimeMillis()), config.forgetSeconds);
            count++;
        }
        if (config.debug && count > 0) {
            logger.at(Level.INFO).log("[NpcAiLab] hearing: %s told %d packmate(s) about %s (%.2f)", npc.getRoleName(), count, noise.kind(), shared);
        }
    }

    double uncertainty(double volume) {
        return config.maxUncertainty * (1 - volume);
    }

    private Vector3d estimate(Vector3d real, double volume) {
        double radius = uncertainty(volume) * Math.sqrt(ThreadLocalRandom.current().nextDouble());
        double angle = ThreadLocalRandom.current().nextDouble() * Math.PI * 2;
        return new Vector3d(real.x + Math.cos(angle) * radius, real.y, real.z + Math.sin(angle) * radius);
    }

    static double distanceGain(double distance, double start, double max) {
        if (distance <= start) return 1;
        if (distance >= max) return 0;
        return 1 - (distance - start) / (max - start);
    }

    private double wallGain(World world, Vector3d from, Vector3d to) {
        int startX = (int) Math.floor(from.x), startY = (int) Math.floor(from.y), startZ = (int) Math.floor(from.z);
        double[] gain = {1};
        BlockIterator.iterateFromTo(from.x, from.y, from.z, to.x, to.y, to.z, (x, y, z, a, b, c, d, e, f) -> {
            if (x == startX && y == startY && z == startZ) return true;
            gain[0] *= 1 - muffle(world, x, y, z);
            return gain[0] > 0;
        });
        return Math.max(0, gain[0]);
    }

    private double muffle(World world, int x, int y, int z) {
        ChunkStore chunks = world.getChunkStore();
        Ref<ChunkStore> section = chunks.getChunkSectionReference(
                ChunkUtil.chunkCoordinate(x), ChunkUtil.chunkCoordinate(y), ChunkUtil.chunkCoordinate(z));
        if (section == null || !section.isValid()) return 0;
        BlockSection blocks = section.getStore().getComponent(section, BlockSection.getComponentType());
        if (blocks == null) return 0;
        int blockId = blocks.get(x, y, z);
        if (blockId == 0) return 0;
        return muffleByBlockId.computeIfAbsent(blockId, Hearing::muffleOf);
    }

    private static double muffleOf(int blockId) {
        BlockType type = BlockType.getAssetMap().getAsset(blockId);
        if (type == null) return 0;
        var packet = type.toPacket();
        PhysicalMaterial material = PhysicalMaterial.getAssetMap().getAsset(packet.physicalMaterialIndex);
        if (material == null) return 0;
        return Math.min(1, material.getAttenuationPerBlock() * packet.soundOcclusionOpacity);
    }

    private void showHeard(Store<EntityStore> store, Vector3d ear, double volume) {
        List<Ref<EntityStore>> viewers = new ArrayList<>();
        store.getResource(EntityModule.get().getPlayerSpatialResourceType())
                .getSpatialStructure().collect(ear, 64, viewers);
        if (viewers.isEmpty()) return;
        int red = (int) Math.round(255 * Math.min(1, volume * 2));
        int green = (int) Math.round(255 * Math.min(1, (1 - volume) * 2));
        Vector3d above = new Vector3d(ear.x, ear.y + 0.8, ear.z);
        ParticleUtil.spawnParticleEffect(config.heardParticle, above, 0f, 0f, 0f, 1f,
                new Color((byte) red, (byte) green, (byte) 0), viewers, store);
    }
}
