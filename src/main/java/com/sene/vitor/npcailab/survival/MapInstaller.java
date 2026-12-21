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
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Pattern;
import java.util.zip.CRC32;
import java.util.zip.GZIPInputStream;

/**
 * Pastes the bundled map into the survival world, copies its default layout and checks every
 * referenced asset exists.
 * A CRC of the bundled files decides when to paste again, keeping an edited layout as a backup. The
 * paste does one chunk column per world task, so no single tick carries the whole map.
 */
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
                mode.log("map %s pasted into world %s: %d blocks in %.1fs", c.mapName, c.worldName, n,
                        (System.nanoTime() - t0) / 1e9);
            });
        }).whenComplete((v, e) -> {
            if (e != null) {
                mode.warn("map install failed: %s", e);
                return;
            }
            validate();
            int[] b;
            try {
                b = box();
            } catch (IOException ex) {
                mode.warn("could not read the map's box: %s", ex);
                b = null;
            }
            mode.mapInstalled(b);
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

    private Path prefabFile() throws IOException {
        SurvivalConfig c = mode.config();
        Path prefab = mode.dataDir().resolve(c.mapName + ".prefab.json");
        if (Files.exists(prefab)) return prefab;
        String res = "/survival/maps/" + c.mapName + ".prefab.json.gz";
        try (InputStream raw = MapInstaller.class.getResourceAsStream(res)) {
            if (raw == null) throw new IOException("missing bundled " + res);
            Files.createDirectories(prefab.getParent());
            try (InputStream in = new GZIPInputStream(raw); OutputStream out = Files.newOutputStream(prefab)) {
                in.transferTo(out);
            }
        }
        return prefab;
    }

    private volatile int[] box;

    int[] box() throws IOException {
        if (box != null) return box;
        BlockSelection sel = PrefabStore.get().getPrefab(prefabFile());
        int[] b = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE,
                Integer.MIN_VALUE};
        int[] d = offset(sel);
        sel.forEachBlock((x, y, z, blk) -> {
            b[0] = Math.min(b[0], x + d[0]); b[1] = Math.min(b[1], y + d[1]); b[2] = Math.min(b[2], z + d[2]);
            b[3] = Math.max(b[3], x + d[0]); b[4] = Math.max(b[4], y + d[1]); b[5] = Math.max(b[5], z + d[2]);
        });
        return box = b;
    }

    private int[] offset(BlockSelection sel) {
        SurvivalConfig c = mode.config();
        return new int[]{sel.getX() + c.mapOriginX - sel.getAnchorX(), sel.getY() + c.mapOriginY - sel.getAnchorY(),
                sel.getZ() + c.mapOriginZ - sel.getAnchorZ()};
    }

    private CompletableFuture<Integer> paste(World world) {
        SurvivalConfig c = mode.config();
        BlockSelection sel;
        int[] box;
        try {
            sel = PrefabStore.get().getPrefab(prefabFile());
            box = box();
        } catch (IOException e) {
            return CompletableFuture.failedFuture(e);
        }
        Vector3i pos = new Vector3i(c.mapOriginX, c.mapOriginY, c.mapOriginZ);
        int[] d = offset(sel);
        Map<Long, BlockSelection> pieces = new LinkedHashMap<>();
        sel.forEachBlock((x, y, z, b) -> piece(pieces, ChunkUtil.indexChunkFromBlock(x + d[0], z + d[2]), sel)
                .addBlockAtLocalPos(x, y, z, b.blockId(), b.rotation(), b.filler(), b.supportValue(), b.holder()));
        sel.forEachFluid((x, y, z, fluid, level) -> piece(pieces, ChunkUtil.indexChunkFromBlock(x + d[0], z + d[2]),
                sel).addFluidAtLocalPos(x, y, z, fluid, level));
        mode.log("pasting %s (%d blocks) into %s, box %d,%d,%d .. %d,%d,%d", c.mapName, sel.getBlockCount(),
                world.getName(),
                box[0], box[1], box[2], box[3], box[4], box[5]);
        CompletableFuture<Integer> chain = CompletableFuture.completedFuture(0);
        for (int cx = box[0] >> ChunkUtil.BITS; cx <= box[3] >> ChunkUtil.BITS; cx++) {
            for (int cz = box[2] >> ChunkUtil.BITS; cz <= box[5] >> ChunkUtil.BITS; cz++) {
                long column = ChunkUtil.indexChunk(cx, cz);
                int x0 = Math.max(box[0], cx << ChunkUtil.BITS), x1 = Math.min(box[3],
                        ((cx + 1) << ChunkUtil.BITS) - 1);
                int z0 = Math.max(box[2], cz << ChunkUtil.BITS), z1 = Math.min(box[5],
                        ((cz + 1) << ChunkUtil.BITS) - 1);
                int cxf = cx, czf = cz;
                chain = chain.thenComposeAsync(n -> world.getChunkStore().getChunkReferenceAsync(column,
                        GetChunkFlags.SET_TICKING)
                                .thenComposeAsync(r -> BoxReader.loadSections(world, cxf, czf, box[1], box[4]),
                                world).thenApply(v -> n), world)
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

    CompletableFuture<Path> export(World world) {
        int[] box;
        String header;
        BlockSelection sel;
        try {
            box = box();
            sel = PrefabStore.get().getPrefab(prefabFile());
            Path prefab = prefabFile();
            try (InputStream in = Files.newInputStream(prefab)) {
                header = new String(in.readNBytes(200));
            }
        } catch (IOException e) {
            return CompletableFuture.failedFuture(e);
        }
        SurvivalConfig c = mode.config();
        Map<Long, String> placed = new HashMap<>();
        for (MapLayout.Spot s : mode.layout().spots) {
            if (s.block.isEmpty()) continue;
            for (int x = 0; x < Math.max(1, s.sx); x++) for (int y = 0; y < Math.max(1,
                    s.sy); y++) for (int z = 0; z < Math.max(1, s.sz); z++)
                placed.put(cellKey(s.bx() + x, s.by() + y, s.bz() + z), s.block);
        }
        int barrier = BlockType.getAssetMap().getIndex("Barrier");
        Set<String> furniture = new HashSet<>(placed.values());
        int[] d = offset(sel);
        StringBuilder json = new StringBuilder(32 << 20);
        json.append("{\"version\":").append(headerInt(header, "version", 8))
                .append(",\"blockIdVersion\":").append(headerInt(header, "blockIdVersion", 11))
                .append(",\"anchorX\":0,\"anchorY\":0,\"anchorZ\":0,\"blocks\":[");
        int[] counts = new int[3];
        BoxReader.Visitor write = (x, y, z, id, rotation, filler) -> {
            if (counts[0]++ > 0) json.append(',');
            json.append("{\"x\":").append(x - c.mapOriginX).append(",\"y\":").append(y - c.mapOriginY).append(",\"z\":").append(z - c.mapOriginZ)
                    .append(",\"name\":\"").append(BlockType.getAssetMap().getAsset(id).getId()).append('"');
            if (rotation != 0) json.append(",\"rotation\":").append(rotation);
            json.append('}');
        };
        long t0 = System.nanoTime();
        return BoxReader.read(world, box, (x, y, z, id, rotation, filler) -> {
            BlockType type = id <= 0 ? null : BlockType.getAssetMap().getAsset(id);
            if (type == null || id == barrier) return;
            if (filler != 0) {
                if (!furniture.contains(type.getId())) return;
                BlockSelection.BlockHolder under = sel.getBlockHolderAtWorldPos(x - d[0] + sel.getX(),
                        y - d[1] + sel.getY(), z - d[2] + sel.getZ());
                counts[2]++;
                if (under != null && under.blockId() > 0 && under.blockId() != barrier && under.filler() == 0)
                    write.block(x, y, z, under.blockId(), under.rotation(), 0);
                return;
            }
            if (type.getId().equals(placed.get(cellKey(x, y, z)))) counts[1]++;
            else write.block(x, y, z, id, rotation, filler);
        }).thenApplyAsync(v -> {
            json.append("],\"fluids\":[]}");
            Path out = mode.dataDir().resolve(c.mapName + ".export.prefab.json");
            try {
                Files.writeString(out, json);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            mode.log("export: %d blocks to %s (%d spot blocks left out, %d cells under their filler parts from the "
                    + "bundled map, box %d,%d,%d .. %d,%d,%d, %.1fs)", counts[0], out, counts[1], counts[2],
                    box[0], box[1], box[2], box[3], box[4], box[5], (System.nanoTime() - t0) / 1e9);
            return out;
        });
    }

    private static long cellKey(int x, int y, int z) {
        return ((long) x & 0x1FFFFF) << 42 | ((long) y & 0x1FFFFF) << 21 | ((long) z & 0x1FFFFF);
    }

    private static int headerInt(String json, String key, int fallback) {
        var m = Pattern.compile("\"" + key + "\"\\s*:\\s*(\\d+)").matcher(json);
        return m.find() ? Integer.parseInt(m.group(1)) : fallback;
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
        for (String id : List.of(c.keyParticle, c.throwBreakParticle, c.overlayParticle, c.guideParticle,
                c.hintParticle)) {
            checked++;
            if (!id.isBlank() && ParticleSystem.getAssetMap().getAsset(id) == null) missing.add("particle " + id);
        }
        for (String id : List.of(c.hunterRole,
                c.batsRole)) { checked++; if (!NPCPlugin.get().hasRoleName(id)) missing.add("NPC role " + id); }
        MapLayout l = mode.layout();
        for (MapLayout.Type t : List.of(MapLayout.Type.start, MapLayout.Type.lobby, MapLayout.Type.door,
                MapLayout.Type.den)) {
            checked++;
            if (l.first(t) == null) missing.add("layout spot " + t);
        }
        checked++;
        if (l.spots(MapLayout.Type.key).size() < c.keysNeeded) missing.add("layout key spots "
                + "(have " + l.spots(MapLayout.Type.key).size() + ", need " + c.keysNeeded + ")");
        for (String m : missing) mode.warn("validation: missing %s", m);
        mode.log("validation: %d checks, %d missing%s", checked, missing.size(),
                missing.isEmpty() ? " - all good" : "");
    }
}
