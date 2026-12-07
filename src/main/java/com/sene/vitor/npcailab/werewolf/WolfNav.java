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

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.universe.world.chunk.BlockOperations;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.core.util.FillerBlockUtil;
import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.server.core.universe.world.chunk.WorldChunk;
import com.hypixel.hytale.server.core.universe.world.chunk.section.ChunkSection;
import com.hypixel.hytale.server.core.universe.world.storage.GetChunkFlags;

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
            broken.clear();
            if (world != null) build(world, box);
        });
        SurvivalEvents.onMatchState(e -> {
            World w = world;
            if (w != null && (e.to() == com.sene.vitor.npcailab.survival.Match.State.LOBBY || e.to() == com.sene.vitor.npcailab.survival.Match.State.RUNNING)) w.execute(() -> restoreBroken(w));
        });
        SurvivalEvents.onBlockChanged(e -> {
            WalkGrid g = grid;
            if (g == null) return;
            int changed = mark(g, e.x(), e.y(), e.z(), BlockType.getAssetMap().getAsset(BlockType.getAssetMap().getIndex(e.blockId())));
            if (changed > 0 && wolf.config().debug) wolf.log("nav: %s at %d %d %d changed %d wolf cells", e.blockId(), e.x(), e.y(), e.z(), changed);
        });
    }

    private int mark(WalkGrid g, int x, int y, int z, BlockType t) {
        boolean door = t != null && t.isDoor() && !t.getId().contains("Trapdoor"), brk = !door && breakable(t);
        return g.setBlock(x, y, z, !door && !brk && solid(t), door, brk);
    }

    private void remark(World w, WalkGrid g, int cx, int cy, int cz, int r) {
        for (int x = cx - r; x <= cx + r; x++) for (int y = cy - r; y <= cy + r; y++) for (int z = cz - r; z <= cz + r; z++) {
            Ref<ChunkStore> section = w.getChunkStore().getChunkSectionReferenceAtBlock(x, y, z);
            BlockSection s = section == null || !section.isValid() ? null : w.getChunkStore().getStore().getComponent(section, BlockSection.getComponentType());
            if (s != null) mark(g, x, y, z, BlockType.getAssetMap().getAsset(s.get(x, y, z)));
        }
    }

    private boolean breakable(BlockType t) {
        return t != null && com.sene.vitor.npcailab.config.SensesConfig.matchesAny(t.getId().replace("*", ""), wolf.config().breakBlocks);
    }

    private final List<Object[]> broken = new java.util.concurrent.CopyOnWriteArrayList<>();

    public int breakCell(Store<EntityStore> store, WalkGrid g, int cell, String why) {
        World w = store.getExternalData().getWorld();
        WerewolfConfig c = wolf.config();
        int f = g.body().footprint(), n = 0;
        for (int i = 0; i < f; i++) for (int j = 0; j < f; j++) for (int h = 0; h < g.body().standCells(); h++) {
            int x = g.x(cell) + i, y = g.y(cell) + h, z = g.z(cell) + j;
            if (!g.blocks().door(x, y, z) && !g.blocks().breakable(x, y, z)) continue;
            Ref<ChunkStore> section = w.getChunkStore().getChunkSectionReferenceAtBlock(x, y, z);
            BlockSection s = section == null || !section.isValid() ? null : w.getChunkStore().getStore().getComponent(section, BlockSection.getComponentType());
            if (s == null) continue;
            int filler = s.getFiller(x, y, z), bx = x, by = y, bz = z;
            if (filler != 0) {
                bx -= FillerBlockUtil.unpackX(filler);
                by -= FillerBlockUtil.unpackY(filler);
                bz -= FillerBlockUtil.unpackZ(filler);
                section = w.getChunkStore().getChunkSectionReferenceAtBlock(bx, by, bz);
                s = section == null || !section.isValid() ? null : w.getChunkStore().getStore().getComponent(section, BlockSection.getComponentType());
                if (s == null) continue;
            }
            BlockType t = BlockType.getAssetMap().getAsset(s.get(bx, by, bz));
            if (t == null || t.getMaterial() == BlockMaterial.Empty) continue;
            int rotation = s.getRotationIndex(bx, by, bz);
            if (!com.sene.vitor.npcailab.survival.Survival.setBlock(w, bx, by, bz, "Empty", 0)) continue;
            broken.add(new Object[]{bx, by, bz, t.getId(), rotation});
            n++;
            int sound = com.hypixel.hytale.server.core.asset.type.soundevent.config.SoundEvent.getAssetMap().getIndex(c.breakSound);
            if (sound >= 0) com.hypixel.hytale.server.core.universe.world.SoundUtil.playSoundEvent3d(sound, com.hypixel.hytale.protocol.SoundCategory.SFX, bx + 0.5, by + 0.5, bz + 0.5, store);
            if (!c.breakParticle.isBlank()) com.hypixel.hytale.server.core.universe.world.ParticleUtil.spawnParticleEffect(c.breakParticle, new org.joml.Vector3d(bx + 0.5, by + 0.8, bz + 0.5), store);
            wolf.log("break: %s at %d %d %d (%s)", t.getId(), bx, by, bz, why);
        }
        remark(w, g, g.x(cell), g.y(cell), g.z(cell), 2 + f);
        if (n == 0) wolf.log("break: nothing left at %d %d %d, nav map refreshed (%s)", g.x(cell), g.y(cell), g.z(cell), why);
        return n;
    }

    public void restoreBroken(World w) {
        if (broken.isEmpty()) return;
        int n = 0;
        WalkGrid g = grid;
        for (Object[] b : broken) {
            if (com.sene.vitor.npcailab.survival.Survival.setBlock(w, (int) b[0], (int) b[1], (int) b[2], (String) b[3], (int) b[4])) n++;
            if (g != null) remark(w, g, (int) b[0], (int) b[1], (int) b[2], 2);
        }
        wolf.log("break: restored %d of %d broken blocks", n, broken.size());
        broken.clear();
    }

    public WalkGrid grid() {
        return grid;
    }

    private static boolean solid(BlockType t) {
        return t != null && t.getMaterial() != BlockMaterial.Empty;
    }

    private final java.util.Set<Long> doorsPending = java.util.concurrent.ConcurrentHashMap.newKeySet();

    public void openDoors(Store<EntityStore> store, WalkGrid g, int cell) {
        World w = store.getExternalData().getWorld();
        int f = g.body().footprint();
        for (int i = 0; i < f; i++) for (int j = 0; j < f; j++) for (int h = 0; h < g.body().standCells(); h++) {
            int x = g.x(cell) + i, y = g.y(cell) + h, z = g.z(cell) + j;
            long key = ((long) x & 0x1FFFFF) << 42 | ((long) y & 0x1FFFFF) << 21 | ((long) z & 0x1FFFFF);
            if (!g.blocks().door(x, y, z) || !doorsPending.add(key)) continue;
            w.execute(() -> {
                doorsPending.remove(key);
                openDoor(w, x, y, z);
            });
        }
    }

    private void openDoor(World w, int x, int y, int z) {
        Ref<ChunkStore> section = w.getChunkStore().getChunkSectionReferenceAtBlock(x, y, z);
        BlockSection s = section == null || !section.isValid() ? null : w.getChunkStore().getStore().getComponent(section, BlockSection.getComponentType());
        if (s == null) return;
        int filler = s.getFiller(x, y, z);
        if (filler != 0) {
            x -= FillerBlockUtil.unpackX(filler);
            y -= FillerBlockUtil.unpackY(filler);
            z -= FillerBlockUtil.unpackZ(filler);
            section = w.getChunkStore().getChunkSectionReferenceAtBlock(x, y, z);
            s = section == null || !section.isValid() ? null : w.getChunkStore().getStore().getComponent(section, BlockSection.getComponentType());
            if (s == null) return;
        }
        BlockType t = BlockType.getAssetMap().getAsset(s.get(x, y, z));
        if (t == null || !t.isDoor() || t.getId().contains("Trapdoor")) return;
        String state = t.getStateForBlock(t);
        if (state != null && state.startsWith("Open")) return;
        BlockOperations.setBlockInteractionState(w.getChunkStore(), section, x, y, z, t, "OpenDoorIn", false);
        if (wolf.config().debug) wolf.log("door: opened %s at %d %d %d", t.getId(), x, y, z);
    }

    private final List<WorldChunk> held = new java.util.ArrayList<>();
    private final java.util.Set<ChunkSection> heldSections = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private volatile boolean holding;

    public CompletableFuture<Void> holdMap(boolean hold) {
        holding = hold;
        if (world == null || box == null) return CompletableFuture.completedFuture(null);
        World w = world;
        if (!hold) {
            return CompletableFuture.runAsync(() -> {
                held.forEach(WorldChunk::removeKeepLoaded);
                held.clear();
                heldSections.forEach(ChunkSection::removeKeepLoaded);
                heldSections.clear();
            }, w);
        }
        List<CompletableFuture<Ref<ChunkStore>>> loads = new java.util.ArrayList<>();
        for (int cx = box[0] >> ChunkUtil.BITS; cx <= box[3] >> ChunkUtil.BITS; cx++)
            for (int cz = box[2] >> ChunkUtil.BITS; cz <= box[5] >> ChunkUtil.BITS; cz++)
                loads.add(w.getChunkStore().getChunkReferenceAsync(ChunkUtil.indexChunk(cx, cz), GetChunkFlags.SET_TICKING));
        return CompletableFuture.allOf(loads.toArray(CompletableFuture[]::new)).thenComposeAsync(v -> {
            if (held.isEmpty()) {
                for (var load : loads) {
                    Ref<ChunkStore> ref = load.join();
                    WorldChunk chunk = ref == null || !ref.isValid() ? null : w.getChunkStore().getStore().getComponent(ref, WorldChunk.getComponentType());
                    if (chunk == null) continue;
                    chunk.addKeepLoaded();
                    held.add(chunk);
                }
                wolf.log("nav: holding %d map chunk columns loaded and ticking", held.size());
            }
            return keepTicking();
        }, w);
    }

    CompletableFuture<Void> keepTicking() {
        World w = world;
        if (!holding || w == null || box == null) return CompletableFuture.completedFuture(null);
        held.forEach(WorldChunk::resetKeepAlive);
        List<CompletableFuture<Ref<ChunkStore>>> sections = new java.util.ArrayList<>();
        for (int cx = box[0] >> ChunkUtil.BITS; cx <= box[3] >> ChunkUtil.BITS; cx++)
            for (int cz = box[2] >> ChunkUtil.BITS; cz <= box[5] >> ChunkUtil.BITS; cz++) {
                sections.add(w.getChunkStore().getChunkReferenceAsync(ChunkUtil.indexChunk(cx, cz), GetChunkFlags.SET_TICKING));
                for (int sy = box[1] >> ChunkUtil.BITS; sy <= box[4] >> ChunkUtil.BITS; sy++)
                    sections.add(w.getChunkStore().getChunkSectionReferenceAsync(cx, sy, cz, GetChunkFlags.SET_TICKING).thenApply(ref -> {
                        ChunkSection s = ref == null || !ref.isValid() ? null : w.getChunkStore().getStore().getComponent(ref, ChunkSection.getComponentType());
                        if (s != null) {
                            s.resetActiveTimer();
                            s.resetKeepAlive();
                            if (holding && heldSections.add(s)) s.addKeepLoaded();
                        }
                        return ref;
                    }));
            }
        return CompletableFuture.allOf(sections.toArray(CompletableFuture[]::new));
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
            boolean door = t != null && t.isDoor() && !t.getId().contains("Trapdoor"), brk = !door && breakable(t);
            snapshot.set(x, y, z, id < 0 || (!door && !brk && solid(t)), door, brk);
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
