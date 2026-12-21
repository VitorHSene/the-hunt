package com.sene.vitor.npcailab.hearing;

import com.sene.vitor.npcailab.Perf;
import com.sene.vitor.npcailab.config.SensesConfig;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.math.iterator.BlockIterator;
import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.math.shape.Box;
import com.hypixel.hytale.protocol.BlockMaterial;
import com.hypixel.hytale.protocol.Color;
import com.hypixel.hytale.server.core.asset.type.blockhitbox.BlockBoundingBoxes;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.asset.type.physicalmaterial.config.PhysicalMaterial;
import com.hypixel.hytale.server.core.modules.entity.EntityModule;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.universe.world.ParticleUtil;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.npc.components.NPCComponent;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Level;

/**
 * Turns a noise in the world into what nearby NPCs hear: a volume and a guessed position.
 * Volume falls off with distance and with each block a ray passes through. Two rays are cast, one low
 * and one high, and the louder wins, so a sound still carries over a low wall. Quieter sounds give a
 * vaguer guess, and a loud enough one is passed on, weaker, to packmates of the same role.
 * <p>Only NPCs that called NoiseMemory.listen can hear. Muffle values are cached per block id and
 * cleared on a config reload.
 */
public final class Hearing {

    private final HytaleLogger logger;
    private SensesConfig config;
    private final Map<Integer, Double> muffleByBlockId = new HashMap<>();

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
        muffleByBlockId.clear();
    }

    public void emit(World world, Noise noise) {
        long started = Perf.start();
        hear(world, noise);
        Perf.stop("Hearing.emit", started);
    }

    private void hear(World world, Noise noise) {
        Store<EntityStore> store = world.getEntityStore().getStore();
        boolean everywhere = SensesConfig.matchesAny(noise.kind(), config.alwaysHeard);
        List<Ref<EntityStore>> nearby = new ArrayList<>();
        long collectStarted = Perf.start();
        store.getResource(EntityModule.get().getEntitySpatialResourceType())
                .getSpatialStructure()
                .collect(noise.position(), everywhere ? config.alwaysHeardRange : noise.maxDistance(), nearby);
        Perf.stop("Hearing.collect", collectStarted);

        Set<Ref<EntityStore>> told = new HashSet<>();
        for (Ref<EntityStore> listener : nearby) {
            if (!canHear(listener, noise) || told.contains(listener)) continue;
            NPCComponent npc = store.getComponent(listener, NPCComponent.getComponentType());
            if (npc == null) continue;
            TransformComponent transform = store.getComponent(listener, TransformComponent.getComponentType());
            if (transform == null) continue;

            Vector3d feet = transform.getPosition();
            Vector3d ear = new Vector3d(feet.x, feet.y + config.earHeight, feet.z);
            double distance = noise.position().distance(ear);
            double distanceGain = everywhere ? 1 : distanceGain(distance, noise.startDistance(), noise.maxDistance());
            if (distanceGain <= 0) continue;
            long wallsStarted = Perf.start();
            double wallGain = everywhere ? 1 : wallGain(world, noise.position(), ear);
            Perf.stop("Hearing.walls", wallsStarted);
            double volume = distanceGain * wallGain;
            if (volume < config.minAudible) continue;

            long rememberStarted = Perf.start();
            remember(listener, noise, volume);
            Perf.stop("Hearing.remember", rememberStarted);
            long logStarted = Perf.start();
            if (config.debug) {
                logger.at(Level.INFO).log(
                        "hearing: %s at %.0f %.0f %.0f -> %s heard %.2f (distance %.1f, gain %.2f, walls %.2f)",
                        noise.kind(), noise.position().x, noise.position().y, noise.position().z,
                        npc.getRoleName(), volume, distance, distanceGain, wallGain);
                showHeard(store, ear, volume);
            }
            Perf.stop("Hearing.log", logStarted);
            if (volume >= config.packShareMinVolume) tellPack(store, listener, npc, feet, noise, volume, told);
        }
    }

    private static boolean canHear(Ref<EntityStore> listener, Noise noise) {
        return listener.isValid() && !listener.equals(noise.source()) && NoiseMemory.isListening(listener);
    }

    private double wallGain(World world, Vector3d noiseAt, Vector3d ear) {
        Muffles muffles = (x, y, z) -> muffle(world, x, y, z);
        double low = wallGain(muffles, above(noiseAt, config.wallRayLow), ear);
        double high = wallGain(muffles, above(noiseAt, config.wallRayHigh), ear);
        return Math.max(config.wallGainFloor, Math.max(low, high));
    }

    private void remember(Ref<EntityStore> listener, Noise noise, double volume) {
        Vector3d guess = estimate(noise.position(), volume);
        var heard = new NoiseMemory.Heard(noise.kind(), guess, uncertainty(volume), volume, System.currentTimeMillis());
        NoiseMemory.remember(listener, heard, config.forgetSeconds, config.louderHoldsSeconds);
    }

    private void tellPack(Store<EntityStore> store, Ref<EntityStore> listener, NPCComponent npc, Vector3d at,
            Noise noise,
                          double volume, Set<Ref<EntityStore>> told) {
        if (config.packShareRange <= 0) return;
        double shared = volume * config.packShareFactor;
        List<Ref<EntityStore>> near = new ArrayList<>();
        store.getResource(EntityModule.get().getEntitySpatialResourceType())
                .getSpatialStructure().collect(at, config.packShareRange, near);
        int count = 0;
        for (Ref<EntityStore> mate : near) {
            if (mate.equals(listener) || !canHear(mate, noise) || !told.add(mate)) continue;
            NPCComponent other = store.getComponent(mate, NPCComponent.getComponentType());
            if (other == null || !other.getRoleName().equals(npc.getRoleName())) continue;
            remember(mate, noise, shared);
            count++;
        }
        if (config.debug && count > 0) {
            logger.at(Level.INFO).log("hearing: %s told %d packmate(s) about %s (%.2f)",
                    npc.getRoleName(), count, noise.kind(), shared);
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

    interface Muffles {
        double at(int x, int y, int z);
    }

    static Vector3d above(Vector3d p, double height) {
        return new Vector3d(p.x, p.y + height, p.z);
    }

    static double wallGain(Muffles muffles, Vector3d from, Vector3d to) {
        int startX = (int) Math.floor(from.x);
        int startY = (int) Math.floor(from.y);
        int startZ = (int) Math.floor(from.z);
        double[] gain = {1};
        BlockIterator.iterateFromTo(from.x, from.y, from.z, to.x, to.y, to.z, (x, y, z, a, b, c, d, e, f) -> {
            if (x == startX && y == startY && z == startZ) return true;
            gain[0] *= 1 - muffles.at(x, y, z);
            return gain[0] > 0;
        });
        return Math.max(0, gain[0]);
    }

    static double blockMuffle(double fullMuffle, double fill, double fullFill, double partialScale) {
        return fill >= fullFill ? fullMuffle : fullMuffle * fill * partialScale;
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
        return muffleByBlockId.computeIfAbsent(blockId, this::muffleOf);
    }

    private double muffleOf(int blockId) {
        BlockType type = BlockType.getAssetMap().getAsset(blockId);
        if (type == null || type.getMaterial() == BlockMaterial.Empty) return 0;
        var packet = type.toPacket();
        PhysicalMaterial material = PhysicalMaterial.getAssetMap().getAsset(packet.physicalMaterialIndex);
        if (material == null) return 0;
        double perBlock = material.getAttenuationPerBlock() * packet.soundOcclusionOpacity * config.wallMuffleScale;
        double full = Math.min(1, perBlock);
        return blockMuffle(full, fill(type), config.fullBlockFill, config.partialBlockMuffle);
    }

    private static double fill(BlockType type) {
        BlockBoundingBoxes boxes = BlockBoundingBoxes.getAssetMap().getAsset(type.getHitboxTypeIndex());
        if (boxes == null) return 1;
        BlockBoundingBoxes.RotatedVariantBoxes variant = boxes.get(0);
        Box[] parts = variant.hasDetailBoxes() ? variant.getDetailBoxes() : new Box[]{variant.getBoundingBox()};
        double volume = 0;
        for (Box b : parts) {
            double dx = Math.min(1, b.max.x) - Math.max(0, b.min.x);
            double dy = Math.min(1, b.max.y) - Math.max(0, b.min.y);
            double dz = Math.min(1, b.max.z) - Math.max(0, b.min.z);
            if (dx > 0 && dy > 0 && dz > 0) volume += dx * dy * dz;
        }
        return Math.min(1, volume);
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
