package com.sene.vitor.npcailab.werewolf;

import com.hypixel.hytale.protocol.BlockMaterial;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.asset.type.model.config.ModelAsset;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.sene.vitor.npcailab.nav.BlockSnapshot;
import com.sene.vitor.npcailab.nav.Body;
import com.sene.vitor.npcailab.nav.WalkGrid;
import com.sene.vitor.npcailab.survival.BoxReader;
import com.sene.vitor.npcailab.survival.MapLayout;
import com.sene.vitor.npcailab.survival.SurvivalEvents;

import java.util.List;
import java.util.concurrent.CompletableFuture;

public final class WolfNav {

    private static final List<String> FLOORS = List.of("cellar", "ground", "f2", "f3", "attic", "towers");

    private final Werewolf wolf;
    private volatile WalkGrid grid;
    private volatile int originY;
    private volatile int[] box;
    private volatile World world;

    WolfNav(Werewolf wolf) {
        this.wolf = wolf;
        SurvivalEvents.onMapReady(e -> {
            if (e.box() == null) {
                wolf.warn("nav: the map has no box, no walk grid");
                return;
            }
            originY = e.originY();
            box = e.box();
            world = Universe.get().getWorld(e.world());
            if (world != null) build(world, box);
        });
        SurvivalEvents.onBlockChanged(e -> {
            WalkGrid g = grid;
            if (g == null) return;
            BlockType t = BlockType.getAssetMap().getAsset(BlockType.getAssetMap().getIndex(e.blockId()));
            boolean door = t != null && t.isDoor();
            int changed = g.setBlock(e.x(), e.y(), e.z(), !door && solid(t), door);
            if (changed > 0 && wolf.config().debug) wolf.log("nav: %s at %d %d %d changed %d wolf cells", e.blockId(), e.x(), e.y(), e.z(), changed);
        });
    }

    public WalkGrid grid() {
        return grid;
    }

    private static boolean solid(BlockType t) {
        return t != null && t.getMaterial() != BlockMaterial.Empty;
    }

    public CompletableFuture<WalkGrid> rebuild() {
        return world == null || box == null ? null : build(world, box);
    }

    public CompletableFuture<WalkGrid> build(World world, int[] box) {
        Body body = wolf.config().body();
        logBody(body);
        BlockSnapshot snapshot = new BlockSnapshot(box);
        long t0 = System.nanoTime();
        long[] read = new long[1];
        return BoxReader.read(world, box, (x, y, z, id, rotation, filler) -> {
            if (id == 0) return;
            BlockType t = id < 0 ? null : BlockType.getAssetMap().getAsset(id);
            boolean door = t != null && t.isDoor();
            snapshot.set(x, y, z, id < 0 || (!door && solid(t)), door);
        }).thenApplyAsync(v -> {
            read[0] = System.nanoTime();
            WalkGrid g = WalkGrid.build(snapshot, body, wolf.config().costs(), this::band);
            grid = g;
            long t1 = System.nanoTime();
            wolf.log("nav: wolf grid %d cells, %d edges, %d rooms (%d regions with doorways, %d links), %d player-only cells, built in %d ms (world read %d ms)",
                    g.walkableCount(), g.edgeCount(), g.rooms().roomCount(), g.rooms().size(), g.rooms().linkCount(), g.playerOnlyCount(),
                    (t1 - read[0]) / 1_000_000, (read[0] - t0) / 1_000_000);
            return g;
        }).whenComplete((g, e) -> {
            if (e != null) wolf.warn("nav: grid build failed: %s", e);
        });
    }

    static String bandName(int band) {
        return band >= 0 && band < FLOORS.size() ? FLOORS.get(band) : "?";
    }

    private int band(int y) {
        return FLOORS.indexOf(MapLayout.floorOf(y - originY));
    }

    private void logBody(Body body) {
        ModelAsset m = ModelAsset.getAssetMap().getAsset(wolf.config().modelAsset);
        String asset = m == null || m.getBoundingBox() == null ? "asset " + wolf.config().modelAsset + " not found"
                : String.format("asset %s hitbox %.2f x %.2f, crouch offset %.2f, eye %.2f", wolf.config().modelAsset,
                m.getBoundingBox().max.x - m.getBoundingBox().min.x, m.getBoundingBox().max.y - m.getBoundingBox().min.y,
                m.getCrouchOffset(), m.getEyeHeight());
        wolf.log("nav: body %s; %s", body, asset);
    }
}
