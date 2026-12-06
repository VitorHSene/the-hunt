package com.sene.vitor.npcailab.survival;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.server.core.HytaleServer;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.sene.vitor.npcailab.hearing.Hearing;
import org.joml.Vector3d;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.stream.Stream;

public final class Survival {

    private final HytaleLogger logger;
    private final Hearing hearing;
    private final Path configFile, mapDir;
    private volatile SurvivalConfig config;
    private final Map<String, MapLayout> layouts = new ConcurrentHashMap<>();
    private final Map<String, SurvivalRun> runs = new ConcurrentHashMap<>();
    private final Map<UUID, Learning> learning = new ConcurrentHashMap<>();
    private final Map<UUID, int[][]> selections = new ConcurrentHashMap<>();
    private final Set<String> debugWorlds = ConcurrentHashMap.newKeySet();
    private ScheduledFuture<?> clock;

    public Survival(HytaleLogger logger, Hearing hearing, Path dataDir) {
        this.logger = logger;
        this.hearing = hearing;
        this.configFile = dataDir.resolve("survival.properties");
        this.mapDir = dataDir.resolve("survival");
        this.config = SurvivalConfig.load(configFile);
        loadMaps();
        hearing.setFloorNoise((world, at) -> {
            MapLayout layout = layouts.get(world);
            return layout == null ? 1 : layout.floorNoiseAt(at.x, at.y, at.z);
        });
    }

    public SurvivalConfig config() { return config; }
    public Hearing hearing() { return hearing; }

    public void log(String format, Object... args) {
        if (config.debug) logger.at(Level.INFO).log("[NpcAiLab] %s", String.format(format, args));
    }

    public String reload() {
        config = SurvivalConfig.load(configFile);
        loadMaps();
        startClock();
        return "Survival config and " + layouts.size() + " map(s) reloaded from " + configFile.getParent();
    }

    private void loadMaps() {
        layouts.clear();
        if (!Files.isDirectory(mapDir)) return;
        try (Stream<Path> files = Files.list(mapDir)) {
            files.filter(f -> f.getFileName().toString().endsWith(".json")).forEach(f -> {
                String world = f.getFileName().toString().replaceFirst("\\.json$", "");
                layouts.put(world, MapLayout.load(f));
            });
        } catch (IOException e) {
            throw new IllegalStateException("Could not read " + mapDir + ": " + e.getMessage(), e);
        }
    }

    public MapLayout layout(String world) {
        return layouts.computeIfAbsent(world, w -> new MapLayout());
    }

    public void saveLayout(String world) {
        layout(world).save(mapDir.resolve(world + ".json"));
    }

    public Path mapFile(String world) {
        return mapDir.resolve(world + ".json");
    }

    public void startClock() {
        if (clock != null) clock.cancel(false);
        clock = HytaleServer.SCHEDULED_EXECUTOR.scheduleAtFixedRate(this::tickAll, config.tickMillis, config.tickMillis, TimeUnit.MILLISECONDS);
    }

    public void stopClock() {
        if (clock != null) clock.cancel(false);
    }

    private void tickAll() {
        runs.forEach((name, run) -> {
            World world = Universe.get().getWorld(name);
            if (world == null) {
                runs.remove(name);
                return;
            }
            world.execute(() -> {
                try {
                    run.tick();
                } catch (RuntimeException e) {
                    logger.at(Level.WARNING).withCause(e).log("[NpcAiLab] survival tick failed in %s", name);
                }
                if (run.isOver()) runs.remove(name, run);
            });
        });
    }


    public SurvivalRun run(String world) {
        return runs.get(world);
    }

    public String start(World world, Store<EntityStore> store, Ref<EntityStore> player, PlayerRef playerRef) {
        stop(world, store, "restarted");
        MapLayout layout = layout(world.getName());
        if (layout.spots("key").isEmpty() || layout.spots("exit").isEmpty()) {
            return "This map needs at least one key spot and an exit: /sv spot add key, /sv spot add exit.";
        }
        Learning learned = learning.computeIfAbsent(playerRef.getUuid(), u -> new Learning());
        SurvivalRun run = new SurvivalRun(this, world, player, playerRef, layout, learned);
        run.start(store);
        runs.put(world.getName(), run);
        return "Run started. Find the seals, then the exit.";
    }

    public boolean stop(World world, Store<EntityStore> store, String why) {
        SurvivalRun run = runs.remove(world.getName());
        if (run == null) return false;
        run.stop(store, why);
        return true;
    }

    public void onBlock(World world, Ref<EntityStore> who, Vector3d at, boolean broken) {
        SurvivalRun run = runs.get(world.getName());
        if (run != null) run.onBlock(at, broken);
    }

    public Learning learning(UUID player) {
        return learning.computeIfAbsent(player, u -> new Learning());
    }

    public void forget(UUID player) {
        learning.remove(player);
    }


    public void select(UUID player, int corner, int x, int y, int z) {
        selections.computeIfAbsent(player, u -> new int[2][]) [corner] = new int[] {x, y, z};
    }

    public int[][] selection(UUID player) {
        return selections.get(player);
    }

    public boolean toggleDebug(String world) {
        if (debugWorlds.remove(world)) return false;
        debugWorlds.add(world);
        return true;
    }

    public boolean debugOverlay(String world) {
        return debugWorlds.contains(world);
    }
}
