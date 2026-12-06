package com.sene.vitor.npcailab.survival;

import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.asset.type.item.config.Item;
import com.hypixel.hytale.server.core.asset.type.particle.config.ParticleSystem;
import com.hypixel.hytale.server.core.asset.type.soundevent.config.SoundEvent;
import com.hypixel.hytale.server.core.prefab.PrefabStore;
import com.hypixel.hytale.server.core.prefab.selection.standard.BlockSelection;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.GetChunkFlags;
import com.hypixel.hytale.server.npc.NPCPlugin;
import org.joml.Vector3i;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.zip.CRC32;
import java.util.zip.GZIPInputStream;

final class MapInstaller {

    private final SurvivalMode mode;

    MapInstaller(SurvivalMode mode) {
        this.mode = mode;
    }

    private String stamp;

    private String stamp() {
        if (stamp != null) return stamp;
        CRC32 crc = new CRC32();
        for (String ext : new String[]{".prefab.json.gz", ".layout.json"}) {
            try (InputStream in = MapInstaller.class.getResourceAsStream("/survival/maps/" + mode.config().mapName + ext)) {
                if (in != null) crc.update(in.readAllBytes());
            } catch (IOException ignored) {
            }
        }
        return stamp = Long.toHexString(crc.getValue());
    }

    void copyDefaultLayout() {
        Path target = mode.layoutFile();
        Path bundle = mode.dataDir().resolve(mode.config().mapName + ".bundle");
        try {
            String had = Files.exists(bundle) ? Files.readString(bundle).trim() : "";
            if (!had.equals(stamp())) {
                Files.deleteIfExists(mode.dataDir().resolve(mode.config().mapName + ".prefab.json"));
                if (Files.exists(target)) {
                    Path bak = target.resolveSibling(target.getFileName() + ".old-" + (had.isEmpty() ? "map" : had));
                    Files.move(target, bak, StandardCopyOption.REPLACE_EXISTING);
                    mode.log("the bundled map changed; old layout kept as %s", bak.getFileName());
                }
                Files.createDirectories(bundle.getParent());
                Files.writeString(bundle, stamp());
            }
        } catch (IOException e) {
            mode.warn("could not check the bundled map version: %s", e);
        }
        if (Files.exists(target)) return;
        String res = "/survival/maps/" + mode.config().mapName + ".layout.json";
        try (InputStream in = MapInstaller.class.getResourceAsStream(res)) {
            if (in == null) {
                mode.warn("no bundled layout %s; place spots with /sv place", res);
                return;
            }
            Files.createDirectories(target.getParent());
            Files.copy(in, target);
            mode.log("copied the default layout to %s", target);
        } catch (IOException e) {
            mode.warn("could not copy the default layout to %s: %s", target, e);
        }
    }

    void install() {
        SurvivalConfig c = mode.config();
        Universe universe = Universe.get();
        CompletableFuture<World> world;
        World loaded = universe.getWorld(c.worldName);
        if (loaded != null) {
            world = CompletableFuture.completedFuture(loaded);
        } else {
            if (!universe.isWorldLoadable(c.worldName)) {
                Path dir = universe.getWorldsPath().resolve(c.worldName);
                try (InputStream in = MapInstaller.class.getResourceAsStream("/survival/world-config.json")) {
                    Files.createDirectories(dir);
                    Files.copy(in, dir.resolve("config.json"));
                    mode.log("created world folder %s (flat, night, no natural spawns)", dir);
                } catch (IOException | NullPointerException e) {
                    mode.warn("could not create the survival world at %s: %s", dir, e);
                    return;
                }
            }
            world = universe.loadWorld(c.worldName);
        }
        world.thenCompose(w -> {
            Path marker = universe.getWorldsPath().resolve(c.worldName).resolve("senelab-" + c.mapName + ".installed");
            if (Files.exists(marker) && readQuietly(marker).contains("stamp=" + stamp())) {
                mode.log("map %s already in world %s (%s)", c.mapName, c.worldName, marker.getFileName());
                return CompletableFuture.completedFuture(null);
            }
            long t0 = System.nanoTime();
            return paste(w).thenAccept(n -> {
                try {
                    Files.writeString(marker, "stamp=" + stamp() + " map=" + c.mapName + " origin=" + c.mapOriginX + "," + c.mapOriginY + "," + c.mapOriginZ + " blocks=" + n + "\n");
                } catch (IOException e) {
                    mode.warn("pasted but could not write %s: %s", marker, e);
                }
                mode.log("map %s pasted into world %s: %d blocks in %.1fs", c.mapName, c.worldName, n, (System.nanoTime() - t0) / 1e9);
            });
        }).whenComplete((v, e) -> {
            if (e != null) {
                mode.warn("map install failed: %s", e);
                return;
            }
            validate();
            mode.mapInstalled();
            mode.log("ready: world %s, map %s, %d layout spots", c.worldName, c.mapName, mode.layout().spots.size());
        });
    }

    private static String readQuietly(Path p) {
        try {
            return Files.readString(p);
        } catch (IOException e) {
            return "";
        }
    }

    private CompletableFuture<Integer> paste(World world) {
        SurvivalConfig c = mode.config();
        Path prefab = mode.dataDir().resolve(c.mapName + ".prefab.json");
        try {
            if (!Files.exists(prefab)) {
                String res = "/survival/maps/" + c.mapName + ".prefab.json.gz";
                try (InputStream raw = MapInstaller.class.getResourceAsStream(res)) {
                    if (raw == null) return CompletableFuture.failedFuture(new IOException("missing bundled " + res));
                    Files.createDirectories(prefab.getParent());
                    try (InputStream in = new GZIPInputStream(raw); OutputStream out = Files.newOutputStream(prefab)) {
                        in.transferTo(out);
                    }
                }
            }
        } catch (IOException e) {
            return CompletableFuture.failedFuture(e);
        }
        BlockSelection sel = PrefabStore.get().getPrefab(prefab);
        Vector3i pos = new Vector3i(c.mapOriginX, c.mapOriginY, c.mapOriginZ);
        int dx = sel.getX() + pos.x - sel.getAnchorX(), dy = sel.getY() + pos.y - sel.getAnchorY(), dz = sel.getZ() + pos.z - sel.getAnchorZ();
        int[] box = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        Map<Long, BlockSelection> pieces = new LinkedHashMap<>();
        sel.forEachBlock((x, y, z, b) -> {
            int wx = x + dx, wy = y + dy, wz = z + dz;
            box[0] = Math.min(box[0], wx); box[1] = Math.min(box[1], wy); box[2] = Math.min(box[2], wz);
            box[3] = Math.max(box[3], wx); box[4] = Math.max(box[4], wy); box[5] = Math.max(box[5], wz);
            piece(pieces, ChunkUtil.indexChunkFromBlock(wx, wz), sel).addBlockAtLocalPos(x, y, z, b.blockId(), b.rotation(), b.filler(), b.supportValue(), b.holder());
        });
        sel.forEachFluid((x, y, z, fluid, level) -> piece(pieces, ChunkUtil.indexChunkFromBlock(x + dx, z + dz), sel).addFluidAtLocalPos(x, y, z, fluid, level));
        mode.log("pasting %s (%d blocks) into %s, box %d,%d,%d .. %d,%d,%d", c.mapName, sel.getBlockCount(), world.getName(),
                box[0], box[1], box[2], box[3], box[4], box[5]);
        CompletableFuture<Integer> chain = CompletableFuture.completedFuture(0);
        for (int cx = box[0] >> ChunkUtil.BITS; cx <= box[3] >> ChunkUtil.BITS; cx++) {
            for (int cz = box[2] >> ChunkUtil.BITS; cz <= box[5] >> ChunkUtil.BITS; cz++) {
                long column = ChunkUtil.indexChunk(cx, cz);
                int x0 = Math.max(box[0], cx << ChunkUtil.BITS), x1 = Math.min(box[3], ((cx + 1) << ChunkUtil.BITS) - 1);
                int z0 = Math.max(box[2], cz << ChunkUtil.BITS), z1 = Math.min(box[5], ((cz + 1) << ChunkUtil.BITS) - 1);
                chain = chain.thenComposeAsync(n -> world.getChunkStore().getChunkReferenceAsync(column, GetChunkFlags.SET_TICKING).thenApply(r -> n), world)
                        .thenApplyAsync(n -> {
                            BlockSelection empty = new BlockSelection();
                            for (int y = box[1]; y <= box[4]; y++) for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) empty.addEmptyAtWorldPos(x, y, z);
                            empty.placeNoReturn(world, new Vector3i(0, 0, 0), null);
                            BlockSelection p = pieces.get(column);
                            if (p == null) return n;
                            p.placeNoReturn(world, pos, null);
                            return n + p.getBlockCount();
                        }, world);
            }
        }
        return chain;
    }

    private static BlockSelection piece(Map<Long, BlockSelection> pieces, long column, BlockSelection like) {
        return pieces.computeIfAbsent(column, k -> {
            BlockSelection out = new BlockSelection();
            out.copyPropertiesFrom(like);
            return out;
        });
    }

    void validate() {
        SurvivalConfig c = mode.config();
        List<String> missing = new ArrayList<>();
        int checked = 0;
        List<String> items = new ArrayList<>(List.of(c.torchItem, c.keyItem));
        for (String s : c.rewardItems.split(",")) if (!s.isBlank()) items.add(s.trim());
        for (String id : items) { checked++; if (Item.getAssetMap().getAsset(id) == null) missing.add("item " + id); }
        List<String> blocks = new ArrayList<>(List.of(c.doorBlock));
        for (MapLayout.Spot s : mode.layout().spots) if (!s.block.isEmpty()) blocks.add(s.block);
        for (String id : blocks.stream().distinct().toList()) { checked++; if (BlockType.getAssetMap().getIndex(id) < 0) missing.add("block " + id); }
        for (String id : List.of(c.throwBreakSound, c.batsSound, c.doorUnlockSound, c.doorLockedSound)) {
            checked++;
            if (!id.isBlank() && SoundEvent.getAssetMap().getIndex(id) < 0) missing.add("sound " + id);
        }
        for (String id : List.of(c.keyParticle, c.throwBreakParticle, c.overlayParticle, c.guideParticle, c.hintParticle)) {
            checked++;
            if (!id.isBlank() && ParticleSystem.getAssetMap().getAsset(id) == null) missing.add("particle " + id);
        }
        for (String id : List.of(c.hunterRole, c.batsRole)) { checked++; if (!NPCPlugin.get().hasRoleName(id)) missing.add("NPC role " + id); }
        MapLayout l = mode.layout();
        for (MapLayout.Type t : List.of(MapLayout.Type.start, MapLayout.Type.lobby, MapLayout.Type.door, MapLayout.Type.den)) {
            checked++;
            if (l.first(t) == null) missing.add("layout spot " + t);
        }
        checked++;
        if (l.spots(MapLayout.Type.key).size() < c.keysNeeded) missing.add("layout key spots (have " + l.spots(MapLayout.Type.key).size() + ", need " + c.keysNeeded + ")");
        for (String m : missing) mode.warn("validation: missing %s", m);
        mode.log("validation: %d checks, %d missing%s", checked, missing.size(), missing.isEmpty() ? " - all good" : "");
    }
}
