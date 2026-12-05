package com.sene.vitor.npcailab.rest;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.protocol.BlockMaterial;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import org.joml.Vector3d;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public final class RestSpots {

    private RestSpots() {}

    public static Vector3d find(World world, Vector3d around, List<Vector3d> packmates, double radius, int samples,
                                int coverHeight, double packWeight) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        Vector3d best = null;
        double bestScore = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < samples; i++) {
            double angle = random.nextDouble() * Math.PI * 2;
            double r = Math.sqrt(random.nextDouble()) * radius;
            int x = (int) Math.floor(around.x + Math.cos(angle) * r);
            int z = (int) Math.floor(around.z + Math.sin(angle) * r);
            Integer y = standingY(world, x, (int) Math.floor(around.y), z);
            if (y == null) continue;

            double score = covered(world, x, y, z, coverHeight) ? 1 : 0;
            if (!packmates.isEmpty()) {
                double nearest = Double.MAX_VALUE;
                for (Vector3d mate : packmates) nearest = Math.min(nearest, Math.hypot(mate.x - x, mate.z - z));
                score += packWeight * Math.max(0, 1 - nearest / radius);
            }
            score -= 0.2 * r / radius;
            if (score > bestScore) {
                bestScore = score;
                best = new Vector3d(x + 0.5, y, z + 0.5);
            }
        }
        return best;
    }

    private static Integer standingY(World world, int x, int fromY, int z) {
        for (int y = fromY + 3; y >= fromY - 4; y--) {
            if (solid(world, x, y - 1, z) && !solid(world, x, y, z) && !solid(world, x, y + 1, z)) return y;
        }
        return null;
    }

    private static boolean covered(World world, int x, int feetY, int z, int height) {
        for (int y = feetY + 2; y <= feetY + 1 + height; y++) {
            if (solid(world, x, y, z)) return true;
        }
        return false;
    }

    private static boolean solid(World world, int x, int y, int z) {
        ChunkStore chunks = world.getChunkStore();
        Ref<ChunkStore> section = chunks.getChunkSectionReference(
                ChunkUtil.chunkCoordinate(x), ChunkUtil.chunkCoordinate(y), ChunkUtil.chunkCoordinate(z));
        if (section == null || !section.isValid()) return false;
        BlockSection blocks = section.getStore().getComponent(section, BlockSection.getComponentType());
        if (blocks == null) return false;
        int id = blocks.get(x, y, z);
        if (id == 0) return false;
        BlockType type = BlockType.getAssetMap().getAsset(id);
        return type != null && type.getMaterial() == BlockMaterial.Solid;
    }
}
