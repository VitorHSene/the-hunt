package com.sene.vitor.npcailab.survival;

import com.hypixel.hytale.logger.HytaleLogger;
import org.joml.Vector3d;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.logging.Level;

/**
 * Event bus for survival: noises, hiding, torch, keys, match state, bats, map ready and block changes.
 * A listener that throws is logged and the others still run. Each on... call returns a Runnable that
 * removes the listener.
 */
public final class SurvivalEvents {

    private SurvivalEvents() {}

    public enum NoiseSource { WALK, RUN, SPRINT, JUMP, LAND, DOOR, THROW, KEY, BREAK, BATS }

    public record NoiseEvent(String world, Vector3d position, double loudness, NoiseSource source, UUID player) {}

    public record HideEvent(UUID player, MapLayout.Spot spot, boolean entered) {}

    public record TorchEvent(UUID player, boolean lit) {}

    public record KeyEvent(UUID player, int found, int needed, Vector3d position) {}

    public record MatchStateEvent(UUID player, Match.State from, Match.State to, Match.Outcome outcome) {}

    public record BatsEvent(Vector3d position, UUID player) {}

    public record MapReadyEvent(String world, int[] box, int originX, int originY, int originZ) {}

    public record BlockChangedEvent(int x, int y, int z, String blockId) {}

    private static final HytaleLogger LOGGER = HytaleLogger.forEnclosingClass();
    private static final List<Consumer<NoiseEvent>> noise = new CopyOnWriteArrayList<>();
    private static final List<Consumer<HideEvent>> hide = new CopyOnWriteArrayList<>();
    private static final List<Consumer<TorchEvent>> torch = new CopyOnWriteArrayList<>();
    private static final List<Consumer<KeyEvent>> key = new CopyOnWriteArrayList<>();
    private static final List<Consumer<MatchStateEvent>> matchState = new CopyOnWriteArrayList<>();
    private static final List<Consumer<BatsEvent>> bats = new CopyOnWriteArrayList<>();
    private static final List<Consumer<MapReadyEvent>> mapReady = new CopyOnWriteArrayList<>();
    private static final List<Consumer<BlockChangedEvent>> blockChanged = new CopyOnWriteArrayList<>();

    public static Runnable onNoise(Consumer<NoiseEvent> l) { return add(noise, l); }
    public static Runnable onHide(Consumer<HideEvent> l) { return add(hide, l); }
    public static Runnable onTorch(Consumer<TorchEvent> l) { return add(torch, l); }
    public static Runnable onKeyPicked(Consumer<KeyEvent> l) { return add(key, l); }
    public static Runnable onMatchState(Consumer<MatchStateEvent> l) { return add(matchState, l); }
    public static Runnable onBatsDisturbed(Consumer<BatsEvent> l) { return add(bats, l); }
    public static Runnable onMapReady(Consumer<MapReadyEvent> l) { return add(mapReady, l); }
    public static Runnable onBlockChanged(Consumer<BlockChangedEvent> l) { return add(blockChanged, l); }

    static void fire(NoiseEvent e) { call(noise, e); }

    public static void playerNoise(String world, String kind, Vector3d at, double loudness, UUID player) {
        NoiseSource source = switch (kind) {
            case "Walk" -> NoiseSource.WALK;
            case "Run" -> NoiseSource.RUN;
            case "Sprint" -> NoiseSource.SPRINT;
            case "Jump" -> NoiseSource.JUMP;
            case "Land" -> NoiseSource.LAND;
            case "Break" -> NoiseSource.BREAK;
            default -> null;
        };
        if (source != null && player != null) fire(new NoiseEvent(world, new Vector3d(at), loudness, source, player));
    }
    static void fire(HideEvent e) { call(hide, e); }
    static void fire(TorchEvent e) { call(torch, e); }
    static void fire(KeyEvent e) { call(key, e); }
    static void fire(MatchStateEvent e) { call(matchState, e); }
    static void fire(BatsEvent e) { call(bats, e); }
    static void fire(MapReadyEvent e) { call(mapReady, e); }
    static void fire(BlockChangedEvent e) { call(blockChanged, e); }

    private static <T> Runnable add(List<Consumer<T>> list, Consumer<T> l) {
        list.add(l);
        return () -> list.remove(l);
    }

    private static <T> void call(List<Consumer<T>> list, T event) {
        for (Consumer<T> l : list) {
            try {
                l.accept(event);
            } catch (RuntimeException e) {
                LOGGER.at(Level.WARNING).withCause(e).log("survival: a listener failed on %s", event);
            }
        }
    }
}
