package com.sene.vitor.npcailab.survival;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.universe.world.storage.GetChunkFlags;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

public final class BoxReader {

    public interface Visitor {
        void block(int x, int y, int z, int id, int rotation, int filler);
    }

    private BoxReader() {}

    public static CompletableFuture<Void> loadSections(World world, int cx, int cz, int y0, int y1) {
        List<CompletableFuture<?>> loads = new ArrayList<>();
        for (int sy = Math.max(0, y0 >> ChunkUtil.BITS); sy <= y1 >> ChunkUtil.BITS; sy++)
            loads.add(world.getChunkStore().getChunkSectionReferenceAsync(cx, sy, cz, GetChunkFlags.SET_TICKING));
        return CompletableFuture.allOf(loads.toArray(CompletableFuture[]::new));
    }

    public static CompletableFuture<Void> read(World world, int[] box, Visitor visitor) {
        CompletableFuture<Void> chain = CompletableFuture.completedFuture(null);
        for (int cx = box[0] >> ChunkUtil.BITS; cx <= box[3] >> ChunkUtil.BITS; cx++) {
            for (int cz = box[2] >> ChunkUtil.BITS; cz <= box[5] >> ChunkUtil.BITS; cz++) {
                long column = ChunkUtil.indexChunk(cx, cz);
                int x0 = Math.max(box[0], cx << ChunkUtil.BITS), x1 = Math.min(box[3],
                        ((cx + 1) << ChunkUtil.BITS) - 1);
                int z0 = Math.max(box[2], cz << ChunkUtil.BITS), z1 = Math.min(box[5],
                        ((cz + 1) << ChunkUtil.BITS) - 1);
                int cxf = cx, czf = cz;
                chain = chain.thenComposeAsync(v -> world.getChunkStore().getChunkReferenceAsync(column,
                        GetChunkFlags.SET_TICKING), world)
                        .thenComposeAsync(r -> loadSections(world, cxf, czf, box[1], box[4]), world)
                        .thenAcceptAsync(r -> {
                            for (int y = box[1]; y <= box[4]; y++) for (int z = z0; z <= z1; z++) for (int x = x0; x <= x1; x++) {
                                Ref<ChunkStore> ref = world.getChunkStore().getChunkSectionReferenceAtBlock(x, y, z);
                                BlockSection s = ref != null && ref.isValid() ? world.getChunkStore().getStore().getComponent(ref, BlockSection.getComponentType()) : null;
                                if (s == null) visitor.block(x, y, z, -1, 0, 0);
                                else visitor.block(x, y, z, s.get(x, y, z), s.getRotationIndex(x, y, z),
                                        s.getFiller(x, y, z));
                            }
                        }, world);
            }
        }
        return chain;
    }
}
