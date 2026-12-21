package com.sene.vitor.npcailab.werewolf;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.protocol.BlockMaterial;
import com.hypixel.hytale.protocol.SoundCategory;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.asset.type.model.config.ModelAsset;
import com.hypixel.hytale.server.core.asset.type.soundevent.config.SoundEvent;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.ParticleUtil;
import com.hypixel.hytale.server.core.universe.world.SoundUtil;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.chunk.BlockOperations;
import com.hypixel.hytale.server.core.universe.world.chunk.WorldChunk;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;
import com.hypixel.hytale.server.core.universe.world.chunk.section.ChunkSection;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.core.universe.world.storage.GetChunkFlags;
import com.hypixel.hytale.server.core.util.FillerBlockUtil;
import com.sene.vitor.npcailab.config.SensesConfig;
import com.sene.vitor.npcailab.nav.BlockSnapshot;
import com.sene.vitor.npcailab.nav.Body;
import com.sene.vitor.npcailab.nav.WalkGrid;
import com.sene.vitor.npcailab.survival.BoxReader;
import com.sene.vitor.npcailab.survival.MapLayout;
import com.sene.vitor.npcailab.survival.Match;
import com.sene.vitor.npcailab.survival.Survival;
import com.sene.vitor.npcailab.survival.SurvivalEvents;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Owns the wolf's walk grid and changes the world for it: opening doors, breaking blocks, keeping the
 * map loaded.
 * The box is read on the world thread one chunk column at a time, then the grid is built from it and
 * swapped in whole. Broken blocks are put back when a match starts or ends, so every match starts on
 * the same map. While the wolf exists the map's chunks stay loaded and ticking, so it never freezes
 * in a stopped chunk.
 */
public final class WolfNav {

    private static final List<String> FLOORS = List.of("cellar", "ground", "f2", "f3", "attic", "towers");
    private static final int REMARK_RADIUS = 2;
    private static final int KEY_BITS = 21;
    private static final long KEY_MASK = (1L << KEY_BITS) - 1;

    private record Broken(int x, int y, int z, String blockId, int rotation) {}

    private record BaseBlock(int x, int y, int z, BlockSection section, Ref<ChunkStore> sectionRef) {}

    private final Werewolf wolf;
    private volatile WalkGrid grid;
    private volatile int originY;
    private volatile int[] box;
    private volatile World world;
    private final List<Broken> broken = new CopyOnWriteArrayList<>();
    private final Set<Long> doorsPending = ConcurrentHashMap.newKeySet();
    private final List<WorldChunk> held = new ArrayList<>();
    private final Set<ChunkSection> heldSections = ConcurrentHashMap.newKeySet();
    private volatile boolean holding;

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
            broken.clear();
            if (world != null) build(world, box);
        });
        SurvivalEvents.onMatchState(e -> {
            World w = world;
            boolean restart = e.to() == Match.State.LOBBY || e.to() == Match.State.RUNNING;
            if (w != null && restart) w.execute(() -> restoreBroken(w));
        });
        SurvivalEvents.onBlockChanged(e -> {
            WalkGrid g = grid;
            if (g == null) return;
            BlockType type = BlockType.getAssetMap().getAsset(BlockType.getAssetMap().getIndex(e.blockId()));
            int changed = mark(g, e.x(), e.y(), e.z(), type);
            if (changed > 0 && wolf.config().debug) {
                wolf.log("nav: %s at %d %d %d changed %d wolf cells", e.blockId(), e.x(), e.y(), e.z(), changed);
            }
        });
    }

    public WalkGrid grid() {
        return grid;
    }

    private static boolean isDoor(BlockType t) {
        return t != null && t.isDoor() && !t.getId().contains("Trapdoor");
    }

    private boolean isBreakable(BlockType t) {
        return t != null && SensesConfig.matchesAny(t.getId().replace("*", ""), wolf.config().breakBlocks);
    }

    private static boolean isSolid(BlockType t) {
        return t != null && t.getMaterial() != BlockMaterial.Empty;
    }

    private int mark(WalkGrid g, int x, int y, int z, BlockType t) {
        boolean door = isDoor(t);
        boolean breakable = !door && isBreakable(t);
        boolean solid = !door && !breakable && isSolid(t);
        return g.setBlock(x, y, z, solid, door, breakable);
    }

    private void remark(World w, WalkGrid g, int cx, int cy, int cz, int radius) {
        for (int x = cx - radius; x <= cx + radius; x++) {
            for (int y = cy - radius; y <= cy + radius; y++) {
                for (int z = cz - radius; z <= cz + radius; z++) {
                    BlockSection s = section(w, x, y, z);
                    if (s != null) mark(g, x, y, z, BlockType.getAssetMap().getAsset(s.get(x, y, z)));
                }
            }
        }
    }

    private static BlockSection section(World w, int x, int y, int z) {
        Ref<ChunkStore> ref = w.getChunkStore().getChunkSectionReferenceAtBlock(x, y, z);
        if (ref == null || !ref.isValid()) return null;
        return w.getChunkStore().getStore().getComponent(ref, BlockSection.getComponentType());
    }

    private static BaseBlock baseOf(World w, int x, int y, int z) {
        BlockSection s = section(w, x, y, z);
        if (s == null) return null;
        int filler = s.getFiller(x, y, z);
        if (filler != 0) {
            x -= FillerBlockUtil.unpackX(filler);
            y -= FillerBlockUtil.unpackY(filler);
            z -= FillerBlockUtil.unpackZ(filler);
        }
        Ref<ChunkStore> ref = w.getChunkStore().getChunkSectionReferenceAtBlock(x, y, z);
        if (ref == null || !ref.isValid()) return null;
        BlockSection base = w.getChunkStore().getStore().getComponent(ref, BlockSection.getComponentType());
        return base == null ? null : new BaseBlock(x, y, z, base, ref);
    }

    public int breakCell(Store<EntityStore> store, WalkGrid g, int cell, String why) {
        World w = store.getExternalData().getWorld();
        int footprint = g.body().footprint();
        int count = 0;
        for (int i = 0; i < footprint; i++) {
            for (int j = 0; j < footprint; j++) {
                for (int h = 0; h < g.body().standCells(); h++) {
                    int x = g.x(cell) + i;
                    int y = g.y(cell) + h;
                    int z = g.z(cell) + j;
                    if (!g.blocks().door(x, y, z) && !g.blocks().breakable(x, y, z)) continue;
                    if (breakBlock(store, w, x, y, z, why)) count++;
                }
            }
        }
        remark(w, g, g.x(cell), g.y(cell), g.z(cell), REMARK_RADIUS + footprint);
        if (count == 0) {
            wolf.log("break: nothing left at %d %d %d, nav map refreshed (%s)", g.x(cell), g.y(cell), g.z(cell), why);
        }
        return count;
    }

    private boolean breakBlock(Store<EntityStore> store, World w, int x, int y, int z, String why) {
        BaseBlock base = baseOf(w, x, y, z);
        if (base == null) return false;
        BlockType type = BlockType.getAssetMap().getAsset(base.section().get(base.x(), base.y(), base.z()));
        if (type == null || type.getMaterial() == BlockMaterial.Empty) return false;
        int rotation = base.section().getRotationIndex(base.x(), base.y(), base.z());
        if (!Survival.setBlock(w, base.x(), base.y(), base.z(), "Empty", 0)) return false;
        broken.add(new Broken(base.x(), base.y(), base.z(), type.getId(), rotation));
        breakEffects(store, base.x(), base.y(), base.z());
        wolf.log("break: %s at %d %d %d (%s)", type.getId(), base.x(), base.y(), base.z(), why);
        return true;
    }

    private void breakEffects(Store<EntityStore> store, int x, int y, int z) {
        WerewolfConfig c = wolf.config();
        int sound = SoundEvent.getAssetMap().getIndex(c.breakSound);
        if (sound >= 0) SoundUtil.playSoundEvent3d(sound, SoundCategory.SFX, x + 0.5, y + 0.5, z + 0.5, store);
        if (!c.breakParticle.isBlank()) {
            ParticleUtil.spawnParticleEffect(c.breakParticle, new Vector3d(x + 0.5, y + 0.8, z + 0.5), store);
        }
    }

    public void restoreBroken(World w) {
        if (broken.isEmpty()) return;
        int restored = 0;
        WalkGrid g = grid;
        for (Broken b : broken) {
            if (Survival.setBlock(w, b.x(), b.y(), b.z(), b.blockId(), b.rotation())) restored++;
            if (g != null) remark(w, g, b.x(), b.y(), b.z(), REMARK_RADIUS);
        }
        wolf.log("break: restored %d of %d broken blocks", restored, broken.size());
        broken.clear();
    }

    public void openDoors(Store<EntityStore> store, WalkGrid g, int cell) {
        World w = store.getExternalData().getWorld();
        int footprint = g.body().footprint();
        for (int i = 0; i < footprint; i++) {
            for (int j = 0; j < footprint; j++) {
                for (int h = 0; h < g.body().standCells(); h++) {
                    int x = g.x(cell) + i;
                    int y = g.y(cell) + h;
                    int z = g.z(cell) + j;
                    long key = blockKey(x, y, z);
                    if (!g.blocks().door(x, y, z) || !doorsPending.add(key)) continue;
                    w.execute(() -> {
                        doorsPending.remove(key);
                        openDoor(w, x, y, z);
                    });
                }
            }
        }
    }

    private static long blockKey(int x, int y, int z) {
        return (x & KEY_MASK) << (2 * KEY_BITS) | (y & KEY_MASK) << KEY_BITS | (z & KEY_MASK);
    }

    private void openDoor(World w, int x, int y, int z) {
        BaseBlock base = baseOf(w, x, y, z);
        if (base == null) return;
        BlockType type = BlockType.getAssetMap().getAsset(base.section().get(base.x(), base.y(), base.z()));
        if (!isDoor(type)) return;
        String state = type.getStateForBlock(type);
        if (state != null && state.startsWith("Open")) return;
        BlockOperations.setBlockInteractionState(w.getChunkStore(), base.sectionRef(), base.x(), base.y(), base.z(),
                type, "OpenDoorIn", false);
        if (wolf.config().debug) wolf.log("door: opened %s at %d %d %d", type.getId(), base.x(), base.y(), base.z());
    }

    public CompletableFuture<Void> holdMap(boolean hold) {
        holding = hold;
        if (world == null || box == null) return CompletableFuture.completedFuture(null);
        World w = world;
        if (!hold) return CompletableFuture.runAsync(this::releaseHeld, w);

        List<CompletableFuture<Ref<ChunkStore>>> loads = new ArrayList<>();
        forEachColumn((cx, cz) -> loads.add(loadColumn(w, cx, cz)));
        return CompletableFuture.allOf(loads.toArray(CompletableFuture[]::new)).thenComposeAsync(v -> {
            if (held.isEmpty()) keepColumnsLoaded(w, loads);
            return keepTicking();
        }, w);
    }

    private void releaseHeld() {
        held.forEach(WorldChunk::removeKeepLoaded);
        held.clear();
        heldSections.forEach(ChunkSection::removeKeepLoaded);
        heldSections.clear();
    }

    private void keepColumnsLoaded(World w, List<CompletableFuture<Ref<ChunkStore>>> loads) {
        for (var load : loads) {
            Ref<ChunkStore> ref = load.join();
            if (ref == null || !ref.isValid()) continue;
            WorldChunk chunk = w.getChunkStore().getStore().getComponent(ref, WorldChunk.getComponentType());
            if (chunk == null) continue;
            chunk.addKeepLoaded();
            held.add(chunk);
        }
        wolf.log("nav: holding %d map chunk columns loaded and ticking", held.size());
    }

    CompletableFuture<Void> keepTicking() {
        World w = world;
        if (!holding || w == null || box == null) return CompletableFuture.completedFuture(null);
        held.forEach(WorldChunk::resetKeepAlive);
        List<CompletableFuture<Ref<ChunkStore>>> loads = new ArrayList<>();
        int minSectionY = box[1] >> ChunkUtil.BITS;
        int maxSectionY = box[4] >> ChunkUtil.BITS;
        forEachColumn((cx, cz) -> {
            loads.add(loadColumn(w, cx, cz));
            for (int sy = minSectionY; sy <= maxSectionY; sy++) loads.add(keepSectionTicking(w, cx, sy, cz));
        });
        return CompletableFuture.allOf(loads.toArray(CompletableFuture[]::new));
    }

    private CompletableFuture<Ref<ChunkStore>> keepSectionTicking(World w, int cx, int sy, int cz) {
        return w.getChunkStore().getChunkSectionReferenceAsync(cx, sy, cz, GetChunkFlags.SET_TICKING).thenApply(ref -> {
            ChunkSection s = ref == null || !ref.isValid() ? null
                    : w.getChunkStore().getStore().getComponent(ref, ChunkSection.getComponentType());
            if (s != null) {
                s.resetActiveTimer();
                s.resetKeepAlive();
                if (holding && heldSections.add(s)) s.addKeepLoaded();
            }
            return ref;
        });
    }

    private static CompletableFuture<Ref<ChunkStore>> loadColumn(World w, int cx, int cz) {
        return w.getChunkStore().getChunkReferenceAsync(ChunkUtil.indexChunk(cx, cz), GetChunkFlags.SET_TICKING);
    }

    private interface ColumnVisitor {
        void visit(int cx, int cz);
    }

    private void forEachColumn(ColumnVisitor visitor) {
        for (int cx = box[0] >> ChunkUtil.BITS; cx <= box[3] >> ChunkUtil.BITS; cx++) {
            for (int cz = box[2] >> ChunkUtil.BITS; cz <= box[5] >> ChunkUtil.BITS; cz++) visitor.visit(cx, cz);
        }
    }

    public CompletableFuture<WalkGrid> rebuild() {
        return world == null || box == null ? null : build(world, box);
    }

    public CompletableFuture<WalkGrid> build(World world, int[] box) {
        Body body = wolf.config().body();
        logBody(body);
        BlockSnapshot snapshot = new BlockSnapshot(box);
        long startNanos = System.nanoTime();
        long[] readNanos = new long[1];
        return BoxReader.read(world, box, (x, y, z, id, rotation, filler) -> {
            if (id == 0) return;
            BlockType t = id < 0 ? null : BlockType.getAssetMap().getAsset(id);
            boolean door = isDoor(t);
            boolean breakable = !door && isBreakable(t);
            boolean solid = id < 0 || (!door && !breakable && isSolid(t));
            snapshot.set(x, y, z, solid, door, breakable);
        }).thenApplyAsync(v -> {
            readNanos[0] = System.nanoTime();
            WalkGrid g = WalkGrid.build(snapshot, body, wolf.config().costs(), this::band);
            grid = g;
            long buildMs = (System.nanoTime() - readNanos[0]) / 1_000_000;
            long readMs = (readNanos[0] - startNanos) / 1_000_000;
            wolf.log("nav: wolf grid %d cells, %d edges, %d rooms (%d regions with doorways, %d links), "
                            + "%d player-only cells, built in %d ms (world read %d ms)",
                    g.walkableCount(), g.edgeCount(), g.rooms().roomCount(), g.rooms().size(), g.rooms().linkCount(),
                    g.playerOnlyCount(), buildMs, readMs);
            return g;
        }).whenComplete((g, e) -> {
            if (e != null) wolf.warn("nav: grid build failed: %s", e);
        });
    }

    public static String bandName(int band) {
        return band >= 0 && band < FLOORS.size() ? FLOORS.get(band) : "?";
    }

    private int band(int y) {
        return FLOORS.indexOf(MapLayout.floorOf(y - originY));
    }

    private void logBody(Body body) {
        String id = wolf.config().modelAsset;
        ModelAsset m = ModelAsset.getAssetMap().getAsset(id);
        String asset;
        if (m == null || m.getBoundingBox() == null) {
            asset = "asset " + id + " not found";
        } else {
            var bounds = m.getBoundingBox();
            asset = String.format("asset %s hitbox %.2f x %.2f, crouch offset %.2f, eye %.2f", id,
                    bounds.max.x - bounds.min.x, bounds.max.y - bounds.min.y, m.getCrouchOffset(), m.getEyeHeight());
        }
        wolf.log("nav: body %s; %s", body, asset);
    }
}
