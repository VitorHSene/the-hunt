package com.sene.vitor.npcailab.survival;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.sene.vitor.npcailab.survival.hunter.HunterBrain;
import org.joml.Vector3d;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;

/**
 * Static entry point to the survival mode for other packages, like the werewolf.
 * Keeps them off SurvivalMode itself, and every call is safe before the mode is installed.
 */
public final class Survival {

    private static volatile SurvivalMode mode;

    private Survival() {}

    static void install(SurvivalMode m) {
        mode = m;
    }

    public static void caught(PlayerRef player) {
        if (player != null) caught(player.getUuid());
    }

    public static void caught(UUID player) {
        SurvivalMode m = mode;
        if (m != null) m.caught(player, "api");
    }

    public static void freeze(UUID player, boolean frozen) {
        SurvivalMode m = mode;
        if (m != null) m.freeze(player, frozen);
    }

    public static void fadeOut(UUID player, double seconds) {
        SurvivalMode m = mode;
        if (m != null) m.fadeOut(player, seconds);
    }

    public enum Flash { SPOTTED, RED, WHITE }

    public static boolean dread(UUID player, int vignette, boolean hidden, boolean create) {
        SurvivalMode m = mode;
        SurvivalHud hud = m == null ? null : m.hud(player, create);
        if (hud != null) hud.dread(vignette, hidden);
        return hud != null;
    }

    public static boolean flash(UUID player, Flash kind, double seconds, boolean create) {
        SurvivalMode m = mode;
        SurvivalHud hud = m == null ? null : m.hud(player, create);
        if (hud != null) hud.flash(kind, seconds);
        return hud != null;
    }

    public static void clearScreen(UUID player) {
        SurvivalMode m = mode;
        SurvivalHud hud = m == null ? null : m.hud(player, false);
        if (hud == null) return;
        hud.dread(0, false);
        hud.fade(0);
    }

    public static boolean isHidden(UUID player) {
        SurvivalMode m = mode;
        return m != null && m.hideSpot(player) != null;
    }

    public static MapLayout.Spot hideSpot(UUID player) {
        SurvivalMode m = mode;
        return m == null ? null : m.hideSpot(player);
    }

    public static boolean torchLit(UUID player) {
        SurvivalMode m = mode;
        return m != null && m.torchLit(player);
    }

    public static Match.State state() {
        SurvivalMode m = mode;
        return m == null ? Match.State.LOBBY : m.match().state();
    }

    public static int keysFound() {
        SurvivalMode m = mode;
        return m == null ? 0 : m.match().keysFound();
    }

    public static UUID matchPlayer() {
        SurvivalMode m = mode;
        return m == null ? null : m.match().player();
    }

    public static MapLayout layout() {
        SurvivalMode m = mode;
        return m == null ? new MapLayout() : m.layout();
    }

    public static String worldName() {
        SurvivalMode m = mode;
        return m == null ? null : m.config().worldName;
    }

    public static boolean setBlock(World world, int x, int y, int z, String blockId, int rotation) {
        return MapBlocks.setBlock(world, x, y, z, blockId, rotation);
    }

    public static World world() {
        SurvivalMode m = mode;
        return m == null ? null : m.world();
    }

    public static void noise(Vector3d at, double loudness, SurvivalEvents.NoiseSource source) {
        SurvivalMode m = mode;
        if (m != null) m.noise(m.world(), at, loudness, source, m.match().player());
    }

    public interface DebugSource {
        String lines(Store<EntityStore> store, Ref<EntityStore> viewer, Vector3d pos);
    }

    private static final List<DebugSource> debugSources = new CopyOnWriteArrayList<>();
    private static final Map<String, Supplier<HunterBrain>> hunters = new ConcurrentHashMap<>();

    public static void addDebugSource(DebugSource source) {
        debugSources.add(source);
    }

    static List<DebugSource> debugSources() {
        return debugSources;
    }

    public static void registerHunter(String name, Supplier<HunterBrain> factory) {
        hunters.put(name.toLowerCase(), factory);
    }

    static Map<String, Supplier<HunterBrain>> hunters() {
        return hunters;
    }
}
