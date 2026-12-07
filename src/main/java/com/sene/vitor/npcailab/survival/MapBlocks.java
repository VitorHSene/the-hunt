package com.sene.vitor.npcailab.survival;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.universe.world.SetBlockSettings;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.chunk.BlockOperations;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.universe.world.storage.GetChunkFlags;
import com.hypixel.hytale.server.core.util.FillerBlockUtil;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

final class MapBlocks {

    private MapBlocks() {}

    static int blockIdAt(World world, int x, int y, int z) {
        Ref<ChunkStore> ref = world.getChunkStore().getChunkSectionReferenceAtBlock(x, y, z);
        BlockSection s = ref != null && ref.isValid() ? world.getChunkStore().getStore().getComponent(ref,
                BlockSection.getComponentType()) : null;
        return s == null ? -1 : s.get(x, y, z);
    }

    static String blockAt(World world, int x, int y, int z) {
        int id = blockIdAt(world, x, y, z);
        if (id <= 0) return id == 0 ? "Empty" : null;
        BlockType t = BlockType.getAssetMap().getAsset(id);
        return t == null ? null : t.getId();
    }

    static boolean setBlock(World world, int x, int y, int z, String blockId, int rotation) {
        int id = BlockType.getAssetMap().getIndex(blockId);
        BlockType type = id < 0 ? null : BlockType.getAssetMap().getAsset(id);
        Ref<ChunkStore> section = world.getChunkStore().getChunkSectionReferenceAtBlock(x, y, z);
        if (type == null || section == null || !section.isValid()) return false;
        boolean set = BlockOperations.setBlock(world.getChunkStore(), section, x, y, z, id, type, rotation,
                FillerBlockUtil.NO_FILLER, SetBlockSettings.NONE);
        if (set) SurvivalEvents.fire(new SurvivalEvents.BlockChangedEvent(x, y, z, blockId));
        return set;
    }

    static boolean setBlockIfFree(World world, int x, int y, int z, String blockId, int rotation) {
        String here = blockAt(world, x, y, z);
        if (here == null || !(here.equals("Empty") || here.equals(blockId))) return false;
        return !here.equals(blockId) && setBlock(world, x, y, z, blockId, rotation);
    }

    static CompletableFuture<Void> withChunks(World world, List<int[]> cells, Runnable then) {
        Set<Long> columns = new LinkedHashSet<>();
        for (int[] c : cells) columns.add(ChunkUtil.indexChunkFromBlock(c[0], c[2]));
        CompletableFuture<?>[] loads = columns.stream()
                .map(col -> world.getChunkStore().getChunkReferenceAsync(col, GetChunkFlags.SET_TICKING)
                        .thenCompose(r -> BoxReader.loadSections(world, ChunkUtil.xOfChunkIndex(col),
                        ChunkUtil.zOfChunkIndex(col), 0, ChunkUtil.HEIGHT_MINUS_1)))
                .toArray(CompletableFuture[]::new);
        return CompletableFuture.allOf(loads).thenRunAsync(then, world);
    }
}
