package com.sene.vitor.npcailab.survival;

import com.hypixel.hytale.component.AddReason;
import com.hypixel.hytale.component.Holder;
import com.hypixel.hytale.component.NonSerialized;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.RemoveReason;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.math.vector.Rotation3f;
import com.hypixel.hytale.math.vector.Transform;
import com.hypixel.hytale.protocol.AnimationSlot;
import com.hypixel.hytale.protocol.ApplyLookType;
import com.hypixel.hytale.protocol.AttachedToType;
import com.hypixel.hytale.protocol.ClientCameraView;
import com.hypixel.hytale.protocol.Color;
import com.hypixel.hytale.protocol.ColorLight;
import com.hypixel.hytale.protocol.Direction;
import com.hypixel.hytale.protocol.GameMode;
import com.hypixel.hytale.protocol.MovementSettings;
import com.hypixel.hytale.protocol.MovementStates;
import com.hypixel.hytale.protocol.Position;
import com.hypixel.hytale.protocol.PositionType;
import com.hypixel.hytale.protocol.RotationType;
import com.hypixel.hytale.protocol.ServerCameraSettings;
import com.hypixel.hytale.protocol.SoundCategory;
import com.hypixel.hytale.protocol.packets.camera.SetServerCamera;
import com.hypixel.hytale.protocol.packets.interface_.EventTitleStyle;
import com.hypixel.hytale.protocol.packets.interface_.HudComponent;
import com.hypixel.hytale.server.core.HytaleServer;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.asset.type.soundevent.config.SoundEvent;
import com.hypixel.hytale.server.core.entity.AnimationUtils;
import com.hypixel.hytale.server.core.entity.Frozen;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.entity.entities.player.CameraManager;
import com.hypixel.hytale.server.core.entity.entities.player.movement.MovementManager;
import com.hypixel.hytale.server.core.entity.movement.MovementStatesComponent;
import com.hypixel.hytale.server.core.inventory.InventoryComponent;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.modules.entity.DespawnComponent;
import com.hypixel.hytale.server.core.modules.entity.EntityModule;
import com.hypixel.hytale.server.core.modules.entity.component.DynamicLight;
import com.hypixel.hytale.server.core.modules.entity.component.HeadRotation;
import com.hypixel.hytale.server.core.modules.entity.component.Invulnerable;
import com.hypixel.hytale.server.core.modules.entity.component.ModelComponent;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.item.ItemComponent;
import com.hypixel.hytale.server.core.modules.entity.item.PreventPickup;
import com.hypixel.hytale.server.core.modules.entity.teleport.Teleport;
import com.hypixel.hytale.server.core.modules.entitystats.EntityStatMap;
import com.hypixel.hytale.server.core.modules.entitystats.asset.DefaultEntityStatTypes;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.ParticleUtil;
import com.hypixel.hytale.server.core.universe.world.SetBlockSettings;
import com.hypixel.hytale.server.core.universe.world.SoundUtil;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.chunk.BlockOperations;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.core.universe.world.storage.GetChunkFlags;
import com.hypixel.hytale.server.core.util.EventTitleUtil;
import com.hypixel.hytale.server.core.util.FillerBlockUtil;
import com.hypixel.hytale.server.npc.NPCPlugin;
import com.sene.vitor.npcailab.config.SensesConfig;
import com.sene.vitor.npcailab.hearing.Hearing;
import com.sene.vitor.npcailab.hearing.Noise;
import com.sene.vitor.npcailab.survival.MapLayout.Spot;
import com.sene.vitor.npcailab.survival.MapLayout.Type;
import com.sene.vitor.npcailab.survival.Match.Outcome;
import com.sene.vitor.npcailab.survival.Match.State;
import com.sene.vitor.npcailab.survival.SurvivalEvents.NoiseSource;
import com.sene.vitor.npcailab.survival.hunter.HunterBrain;
import com.sene.vitor.npcailab.survival.hunter.NoHunter;
import com.sene.vitor.npcailab.survival.hunter.PlaceholderHunter;
import org.joml.Vector3d;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;

public final class SurvivalMode {

    private final HytaleLogger logger;
    private final Hearing hearing;
    private final Path configFile, dataDir;
    private volatile SurvivalConfig config;
    private volatile MapLayout layout = new MapLayout();
    private final Match match = new Match();
    private final Random random = new Random();
    private HunterBrain hunter = new NoHunter();
    private volatile boolean mapReady;

    private static final class PlayerState {
        Spot hiddenIn;
        Vector3d hideFrom;
        Vector3d lastSafe;
        long offNavSince;
        float hideFromYaw;
        boolean torchLit;
        long lastInteract;
        SurvivalHud hud;
        long lastPageMillis;
        GameMode modeBefore;
    }

    private final Map<UUID, PlayerState> players = new ConcurrentHashMap<>();
    private record Thrown(Ref<EntityStore> ref, String item, UUID thrower, long startNanos, Vector3d last, double lastDy) {}
    private final List<Thrown> thrown = new ArrayList<>();
    private final Map<Spot, Ref<EntityStore>> keyEntities = new HashMap<>();
    private final Set<Spot> throwablesLeft = new HashSet<>();
    private final Map<Spot, Long> batsUntil = new HashMap<>();
    private final List<Ref<EntityStore>> batsSpawned = new ArrayList<>();
    private final Set<UUID> overlay = ConcurrentHashMap.newKeySet();
    private final Set<Spot> secretsUsed = new HashSet<>();

    private long startNanos, endAtNanos, nextMarkerNanos, nextOverlayNanos, nextGuideNanos, nextHintNanos;
    private ScheduledFuture<?> clock, introFallback;
    private long introToken;

    public SurvivalMode(HytaleLogger logger, Hearing hearing, Path dataDir) {
        this.logger = logger;
        this.hearing = hearing;
        this.dataDir = dataDir.resolve("survival");
        this.configFile = dataDir.resolve("survival.properties");
        this.config = SurvivalConfig.load(configFile);
        Survival.install(this);
    }

    public SurvivalConfig config() { return config; }
    public MapLayout layout() { return layout; }
    public Match match() { return match; }
    public Path layoutFile() { return dataDir.resolve(config.mapName + ".json"); }
    public Path dataDir() { return dataDir; }
    boolean mapReady() { return mapReady; }

    void log(String format, Object... args) {
        logger.at(Level.INFO).log("[NpcAiLab] survival: %s", String.format(format, args));
    }

    void warn(String format, Object... args) {
        logger.at(Level.WARNING).log("[NpcAiLab] survival: %s", String.format(format, args));
    }

    public World world() {
        return Universe.get().getWorld(config.worldName);
    }

    void onWorld(Runnable r) {
        World w = world();
        if (w == null) return;
        w.execute(() -> {
            try {
                r.run();
            } catch (RuntimeException e) {
                logger.at(Level.WARNING).withCause(e).log("[NpcAiLab] survival: task failed");
            }
        });
    }


    private volatile NavMap nav;

    private void loadNav() {
        String res = "/survival/maps/" + config.mapName + ".nav.gz";
        try (var in = SurvivalMode.class.getResourceAsStream(res)) {
            nav = in == null ? null : NavMap.read(in);
            if (nav == null) warn("no %s: out-of-bounds returns are off", res);
        } catch (IOException e) {
            nav = null;
            warn("could not read %s: %s", res, e);
        }
    }

    void loadLayout() {
        loadNav();
        Path file = layoutFile();
        if (!Files.exists(file)) {
            warn("no layout at %s; the bundled default should have been copied there", file);
            layout = new MapLayout();
            return;
        }
        layout = MapLayout.load(file);
        Map<Type, Integer> counts = new HashMap<>();
        for (Spot s : layout.spots) counts.merge(s.type, 1, Integer::sum);
        log("layout %s: %d spots %s, %d intro shots", file.getFileName(), layout.spots.size(), counts, layout.intro.size());
    }

    public void saveLayout() {
        layout.save(layoutFile());
        log("layout saved to %s (%d spots)", layoutFile(), layout.spots.size());
    }

    public String reload() {
        config = SurvivalConfig.load(configFile);
        loadLayout();
        startClock();
        return "Survival config and layout reloaded (" + layout.spots.size() + " spots).";
    }

    void mapInstalled(int[] box) {
        mapReady = true;
        SurvivalEvents.fire(new SurvivalEvents.MapReadyEvent(config.worldName, box, config.mapOriginX, config.mapOriginY, config.mapOriginZ));
        hunter = newHunter();
        startClock();
    }

    private HunterBrain newHunter() {
        String name = config.hunter.toLowerCase();
        var registered = Survival.hunters().get(name);
        if (registered != null) return registered.get();
        return switch (name) {
            case "none" -> new NoHunter();
            default -> new PlaceholderHunter(this);
        };
    }

    void startClock() {
        if (clock != null) clock.cancel(false);
        clock = HytaleServer.get().getTaskScheduler().scheduleAtFixedRate(() -> onWorld(this::tick),
                config.tickMillis, config.tickMillis, TimeUnit.MILLISECONDS);
    }

    public void shutdown() {
        if (clock != null) clock.cancel(false);
        World w = world();
        if (w != null && match.state() != State.LOBBY) w.execute(() -> reset("server stopping", false));
    }


    Spot hideSpot(UUID player) {
        PlayerState s = players.get(player);
        return s == null ? null : s.hiddenIn;
    }

    boolean torchLit(UUID player) {
        PlayerState s = players.get(player);
        return s != null && s.torchLit;
    }

    private PlayerState state(UUID player) {
        return players.computeIfAbsent(player, u -> new PlayerState());
    }


    public void openPlay(PlayerRef playerRef) {
        if (!mapReady) {
            playerRef.sendMessage(Message.raw("The survival map is still being built. Try /sv play in a few seconds."));
            return;
        }
        World target = world();
        Spot lobby = layout.first(Type.lobby);
        if (target == null || lobby == null) {
            playerRef.sendMessage(Message.raw("Survival is not set up: no world '" + config.worldName + "' or no lobby spot. See the server log."));
            warn("openPlay: world %s loaded=%s, lobby spot=%s", config.worldName, target != null, lobby != null);
            return;
        }
        UUID uuid = playerRef.getUuid();
        if (uuid.equals(match.player()) && match.state() != State.ENDED) {
            playerRef.sendMessage(Message.raw("You are in a match. /sv leave to give up."));
            return;
        }
        boolean here = target.getWorldConfig().getUuid().equals(playerRef.getWorldUuid());
        Ref<EntityStore> ref = playerRef.getReference();
        if (ref == null || !ref.isValid()) return;
        Store<EntityStore> store = ref.getStore();
        World current = store.getExternalData().getWorld();
        current.execute(() -> {
            if (!ref.isValid()) return;
            if (!here || distanceTo(store, ref, lobby) > 6) {
                store.putComponent(ref, Teleport.getComponentType(), Teleport.createForPlayer(target,
                        new Vector3d(lobby.x, lobby.y, lobby.z), new Rotation3f(0f, lobby.yaw, 0f)));
                log("lobby: %s sent to the lobby%s", playerRef.getUsername(), here ? "" : " (from world " + current.getName() + ")");
            }
            showPlayPageLater(uuid, here ? 600 : 2500, null);
        });
    }

    void showPlayPageLater(UUID uuid, long millis, String info) {
        showPlayPageLater(uuid, millis, info, 8);
    }

    private void showPlayPageLater(UUID uuid, long millis, String info, int tries) {
        HytaleServer.get().getTaskScheduler().schedule(() -> onWorld(() -> {
            if (!showPlayPage(uuid, info) && tries > 1) showPlayPageLater(uuid, 1000, info, tries - 1);
        }), millis, TimeUnit.MILLISECONDS);
    }

    private boolean showPlayPage(UUID uuid, String info) {
        PlayerRef playerRef = Universe.get().getPlayer(uuid);
        World w = world();
        if (playerRef == null || w == null) return true;
        if (uuid.equals(match.player()) && match.state() != State.LOBBY) return true;
        if (!w.getWorldConfig().getUuid().equals(playerRef.getWorldUuid())) return false;
        Ref<EntityStore> ref = playerRef.getReference();
        if (ref == null || !ref.isValid() || ref.getStore() != w.getEntityStore().getStore()) return false;
        Store<EntityStore> store = ref.getStore();
        Player player = store.getComponent(ref, Player.getComponentType());
        if (player == null) return false;
        if (info == null) info = lobbyInfo(uuid);
        player.getPageManager().openCustomPage(ref, store, new PlayPage(playerRef, this, info));
        state(uuid).lastPageMillis = System.currentTimeMillis();
        log("lobby: Play screen shown to %s (%s)", playerRef.getUsername(), info.isEmpty() ? "free" : info);
        return true;
    }

    private String lobbyInfo(UUID uuid) {
        if (match.state() == State.LOBBY) return "";
        UUID playing = match.player();
        PlayerRef p = playing == null ? null : Universe.get().getPlayer(playing);
        int place = match.enqueue(uuid);
        return (p == null ? "Someone" : p.getUsername()) + " is playing. You are number " + place + " in the queue.";
    }

    void requestPlay(UUID uuid) {
        onWorld(() -> {
            PlayerRef playerRef = Universe.get().getPlayer(uuid);
            if (playerRef == null) return;
            if (match.state() != State.LOBBY) {
                int place = match.enqueue(uuid);
                playerRef.sendMessage(Message.raw("A match is running. You are number " + place + " in the queue; the Play screen comes back when it is your turn."));
                log("lobby: %s queued at %d", playerRef.getUsername(), place);
                return;
            }
            UUID next = match.nextInQueue();
            if (next != null && !next.equals(uuid) && Universe.get().getPlayer(next) != null) {
                int place = match.enqueue(uuid);
                playerRef.sendMessage(Message.raw("Someone was waiting before you. You are number " + place + " in the queue."));
                return;
            }
            HytaleServer.get().getTaskScheduler().schedule(() -> onWorld(() -> begin(uuid)), 300, TimeUnit.MILLISECONDS);
        });
    }

    void onPlayerReady(PlayerRef playerRef) {
        if (!config.joinOpensPlay || !mapReady) return;
        PlayerState s = state(playerRef.getUuid());
        if (System.currentTimeMillis() - s.lastPageMillis < 5000) return;
        if (playerRef.getUuid().equals(match.player()) && match.state() != State.LOBBY) return;
        s.lastPageMillis = System.currentTimeMillis();
        openPlay(playerRef);
    }

    void onPlayerLeft(UUID uuid) {
        match.dequeue(uuid);
        overlay.remove(uuid);
        if (uuid.equals(match.player())) onWorld(() -> reset("the player left", false));
        players.remove(uuid);
    }


    public String begin(UUID uuid) {
        return begin(uuid, true);
    }

    public String begin(UUID uuid, boolean intro) {
        PlayerRef playerRef = Universe.get().getPlayer(uuid);
        World w = world();
        if (playerRef == null || w == null) return "No such player or no survival world.";
        if (match.state() != State.LOBBY) return "A match is already " + match.state() + ".";
        Spot start = layout.first(Type.start);
        if (start == null) return "The layout has no start spot (/sv place start).";
        if (layout.first(Type.door) == null) return "The layout has no old door (/sv place door).";
        List<Spot> candidates = layout.spots(Type.key);
        if (candidates.size() < config.keysNeeded) return "The layout has " + candidates.size() + " key spots, needs " + config.keysNeeded + ".";
        if (!w.getWorldConfig().getUuid().equals(playerRef.getWorldUuid())) {
            openPlay(playerRef);
            return "Sent to the lobby first; press Play there.";
        }
        Ref<EntityStore> ref = playerRef.getReference();
        if (ref == null || !ref.isValid()) return "Player not loaded.";
        Store<EntityStore> store = w.getEntityStore().getStore();

        List<Spot> keys = Match.chooseKeys(candidates, config.keysNeeded, random);
        match.begin(uuid, keys);
        fireState(uuid, State.LOBBY, State.INTRO);
        log("match: %s starts; keys at %s", playerRef.getUsername(), keys.stream().map(Spot::describe).toList());

        prepareMap(w, store);
        kit(store, ref);
        refill(store, ref);
        matchPlayerSetup(store, ref, playerRef, true);
        teleport(store, ref, w, start.x, start.y, start.z, start.yaw, 0f);

        PlayerState ps = state(uuid);
        if (ps.hud == null) ps.hud = new SurvivalHud(playerRef);
        Player player = store.getComponent(ref, Player.getComponentType());
        if (player != null) player.getHudManager().addCustomHud(playerRef, ps.hud);
        updateStatus(uuid, ps);

        if (intro && config.introEnabled && !layout.intro.isEmpty()) playIntro(playerRef, ps, start);
        else run();
        return "Match started for " + playerRef.getUsername() + ".";
    }

    private void playIntro(PlayerRef playerRef, PlayerState ps, Spot start) {
        long token = ++introToken;
        setVanillaHud(playerRef, "");
        ps.hud.fade(SurvivalHud.MAX_FADE);
        ps.hud.letterbox(config.introLetterbox);
        double seconds = IntroCinematic.play(playerRef, layout.intro, () -> onWorld(() -> introDone(token, "client finished the sequence")));
        fadeTo(ps.hud, 0, config.introFadeSeconds, 0.3);
        fadeTo(ps.hud, SurvivalHud.MAX_FADE, config.introFadeSeconds, Math.max(0, seconds - IntroCinematic.AFTER_CUT - config.introFadeSeconds));
        log("intro: %d shots, %.1fs, for %s", layout.intro.size(), seconds, playerRef.getUsername());
        stageActor(token);
        if (introFallback != null) introFallback.cancel(false);
        introFallback = HytaleServer.get().getTaskScheduler().schedule(() -> onWorld(() -> introDone(token, "fallback timer")),
                (long) ((seconds + config.introFallbackSeconds) * 1000), TimeUnit.MILLISECONDS);
    }

    private Ref<EntityStore> actor;

    private void stageActor(long token) {
        Spot at = layout.first(Type.actor);
        World w = world();
        if (!config.introWolf || at == null || w == null || layout.intro.size() < 2) return;
        Store<EntityStore> store = w.getEntityStore().getStore();
        removeActor(store);
        var spawned = NPCPlugin.get().spawnNPC(store, config.hunterRole, null, new Vector3d(at.x, at.y, at.z), new Rotation3f(0f, at.yaw, 0f));
        if (spawned == null) {
            warn("intro: could not spawn the actor %s", config.hunterRole);
            return;
        }
        actor = spawned.first();
        store.putComponent(actor, Frozen.getComponentType(), Frozen.get());
        store.putComponent(actor, Invulnerable.getComponentType(), Invulnerable.INSTANCE);
        store.putComponent(actor, EntityStore.REGISTRY.getNonSerializedComponentType(), NonSerialized.get());
        if (config.introWolfLight > 0) store.putComponent(actor, DynamicLight.getComponentType(), new DynamicLight(new ColorLight(
                (byte) config.introWolfLight, (byte) 15, (byte) 9, (byte) 5)));
        standStill(store, actor);
        double cue = config.introWolfAnimationDelay;
        for (int i = 1; i < layout.intro.size() - 1; i++) cue += Math.max(0.1, layout.intro.get(i).seconds);
        double at0 = cue;
        HytaleServer.get().getTaskScheduler().schedule(() -> onWorld(() -> {
            if (token != introToken || actor == null || !actor.isValid()) return;
            standStill(actor.getStore(), actor);
            AnimationUtils.playAnimation(actor, AnimationSlot.Action, config.introWolfAnimation, true, actor.getStore());
            log("intro: actor plays %s at %.1fs", config.introWolfAnimation, at0);
        }), (long) (cue * 1000), TimeUnit.MILLISECONDS);
        log("intro: actor %s at %s", config.hunterRole, at.describe());
    }

    private static void standStill(Store<EntityStore> store, Ref<EntityStore> ref) {
        MovementStatesComponent movement = store.getComponent(ref, MovementStatesComponent.getComponentType());
        if (movement == null) return;
        MovementStates idle = new MovementStates();
        idle.idle = true;
        idle.horizontalIdle = true;
        idle.onGround = true;
        movement.setMovementStates(idle);
    }

    private void removeActor(Store<EntityStore> store) {
        if (actor != null && actor.isValid()) store.removeEntity(actor, RemoveReason.REMOVE);
        actor = null;
    }

    private void introDone(long token, String why) {
        if (token != introToken || match.state() != State.INTRO) return;
        log("intro: done (%s)", why);
        run();
    }

    private void fadeTo(SurvivalHud hud, int target, double seconds, double delay) {
        int steps = SurvivalHud.MAX_FADE;
        for (int i = 1; i <= steps; i++) {
            int level = target == 0 ? steps - i : i;
            long at = (long) ((delay + seconds * i / steps) * 1000);
            HytaleServer.get().getTaskScheduler().schedule(() -> hud.fade(level), at, TimeUnit.MILLISECONDS);
        }
    }

    void run() {
        if (!match.run()) return;
        UUID uuid = match.player();
        PlayerRef playerRef = Universe.get().getPlayer(uuid);
        World w = world();
        if (playerRef == null || w == null) {
            reset("the player is gone", false);
            return;
        }
        startNanos = System.nanoTime();
        PlayerState ps = state(uuid);
        if (ps.hud != null) {
            ps.hud.letterbox(false);
            ps.hud.fade(SurvivalHud.MAX_FADE);
            fadeTo(ps.hud, 0, config.introFadeSeconds, 0.2);
        }
        Spot start = layout.first(Type.start);
        Ref<EntityStore> ref = playerRef.getReference();
        Store<EntityStore> store = w.getEntityStore().getStore();
        if (start != null && ref != null && ref.isValid()) teleport(store, ref, w, start.x, start.y, start.z, start.yaw, 0f);
        removeActor(store);
        fireState(uuid, State.INTRO, State.RUNNING);
        setVanillaHud(playerRef, config.matchHud);
        hunter = newHunter();
        hunter.start(w, store, layout, uuid);
        title(playerRef, Message.raw("Find the " + match.keysNeeded() + " keys"),
                Message.raw("Then open the old door. Press F to hide, pick things up and use doors."), true);
        log("match: RUNNING for %s with hunter %s", playerRef.getUsername(), hunter.getClass().getSimpleName());
    }

    void caught(UUID uuid, String by) {
        onWorld(() -> {
            if (!uuid.equals(match.player()) || match.state() != State.RUNNING) {
                log("caught: ignored for %s (%s, state %s)", uuid, by, match.state());
                return;
            }
            end(Outcome.CAUGHT, "caught (" + by + ")");
        });
    }

    void end(Outcome outcome, String why) {
        State from = match.state();
        if (!match.end(outcome)) return;
        UUID uuid = match.player();
        PlayerRef playerRef = Universe.get().getPlayer(uuid);
        unhide(uuid, "match ended");
        World w = world();
        if (w != null) hunter.stop(w, w.getEntityStore().getStore());
        double seconds = startNanos == 0 ? 0 : (System.nanoTime() - startNanos) / 1e9;
        log("match: ENDED %s after %.0fs with %d/%d keys (%s)", outcome, seconds, match.keysFound(), match.keysNeeded(), why);
        fireState(uuid, from, State.ENDED);
        if (playerRef != null) {
            String[] title = switch (outcome) {
                case CAUGHT -> new String[]{"Caught", "It found you."};
                case ESCAPED -> new String[]{"Escaped", String.format("You got out in %d:%02d.", (int) seconds / 60, (int) seconds % 60)};
                case BOSS_UNLOCKED -> new String[]{"The armoury", "You are armed. Something stirs below."};
            };
            title(playerRef, Message.raw(title[0]), Message.raw(title[1]), true);
        }
        endAtNanos = outcome == Outcome.ESCAPED ? System.nanoTime() + (long) (config.endResetSeconds * 1e9) : 0;
        if (outcome == Outcome.CAUGHT) {
            HytaleServer.get().getTaskScheduler().schedule(() -> onWorld(() -> showRetryPage(uuid)),
                    (long) (config.caughtScreenSeconds * 1000), TimeUnit.MILLISECONDS);
        }
    }

    private void showRetryPage(UUID uuid) {
        PlayerRef playerRef = Universe.get().getPlayer(uuid);
        if (playerRef == null || !uuid.equals(match.player()) || match.outcome() != Outcome.CAUGHT || match.state() != State.ENDED) return;
        Ref<EntityStore> ref = playerRef.getReference();
        if (ref == null || !ref.isValid()) return;
        Player player = ref.getStore().getComponent(ref, Player.getComponentType());
        if (player == null) return;
        player.getPageManager().openCustomPage(ref, ref.getStore(), new PlayPage(playerRef, this, "", true));
        log("caught: Try again screen shown to %s", playerRef.getUsername());
    }

    void retry(UUID uuid) {
        onWorld(() -> {
            if (!uuid.equals(match.player()) || match.state() != State.ENDED) return;
            UUID next = match.nextInQueue();
            if (next != null && Universe.get().getPlayer(next) != null) {
                reset("caught, someone is waiting", true);
                return;
            }
            reset("caught, try again", false);
            HytaleServer.get().getTaskScheduler().schedule(() -> onWorld(() -> log("match: retry: %s", begin(uuid, config.retryPlaysIntro))),
                    300, TimeUnit.MILLISECONDS);
        });
    }

    public void reset(String why, boolean toLobby) {
        State from = match.state();
        UUID uuid = match.player();
        introToken++;
        unhide(uuid, "reset");
        World w = world();
        Store<EntityStore> store = w == null ? null : w.getEntityStore().getStore();
        if (store != null) {
            hunter.stop(w, store);
            removeActor(store);
            clearEntities(store);
            sealDoor(w, true);
        }
        match.reset();
        secretsUsed.clear();
        batsUntil.clear();
        startNanos = 0;
        endAtNanos = 0;
        if (from != State.LOBBY) fireState(uuid, from, State.LOBBY);
        log("match: reset to LOBBY (%s)", why);
        if (uuid != null) {
            PlayerRef playerRef = Universe.get().getPlayer(uuid);
            PlayerState ps = players.get(uuid);
            if (playerRef != null && playerRef.getReference() != null && playerRef.getReference().isValid() && store != null) {
                Ref<EntityStore> ref = playerRef.getReference();
                Player player = store.getComponent(ref, Player.getComponentType());
                if (player != null && ps != null && ps.hud != null) {
                    player.getHudManager().removeCustomHud(playerRef, SurvivalHud.KEY);
                    ps.hud = null;
                }
                if (config.clearInventory) clearInventory(store, ref);
                matchPlayerSetup(store, ref, playerRef, false);
                Spot lobby = layout.first(Type.lobby);
                if (toLobby && lobby != null && w.getWorldConfig().getUuid().equals(playerRef.getWorldUuid())) {
                    teleport(store, ref, w, lobby.x, lobby.y, lobby.z, lobby.yaw, 0f);
                    showPlayPageLater(uuid, 1200, "Play again?");
                }
            }
        }
        UUID next = match.nextInQueue();
        if (next != null && Universe.get().getPlayer(next) != null) {
            showPlayPageLater(next, 1500, "Your turn.");
            log("lobby: next in the queue is %s", next);
        }
    }

    private void fireState(UUID uuid, State from, State to) {
        SurvivalEvents.fire(new SurvivalEvents.MatchStateEvent(uuid, from, to, match.outcome()));
    }


    private void prepareMap(World w, Store<EntityStore> store) {
        clearEntities(store);
        throwablesLeft.clear();
        for (Spot s : layout.spots) if (s.type == Type.throwable && !s.block.isEmpty()) throwablesLeft.add(s);
        List<Spot> keys = match.remainingKeys();
        furnish(w).thenRunAsync(() -> {
            if (match.state() == State.LOBBY) return;
            for (Spot key : keys) {
                Ref<EntityStore> ref = spawnMarkerItem(store, config.keyItem, new Vector3d(key.x, key.y + 0.3, key.z));
                if (ref != null) keyEntities.put(key, ref);
            }
            log("map: %d throwables, %d keys spawned at %s", throwablesLeft.size(), keyEntities.size(), keys.stream().map(Spot::describe).toList());
        }, w);
    }

    public CompletableFuture<Void> furnish(World w) {
        List<int[]> cells = new ArrayList<>();
        for (Spot s : layout.spots) if (!s.block.isEmpty() || s.type == Type.key) cells.add(new int[]{s.bx(), s.by(), s.bz()});
        return withChunks(w, cells, () -> {
            int placed = 0, kept = 0, blocked = 0;
            for (Spot s : layout.spots) {
                if (s.block.isEmpty() || s.type == Type.door) continue;
                String here = blockAt(w, s.bx(), s.by(), s.bz());
                if (s.block.equals(here)) kept++;
                else if (setBlockIfFree(w, s.bx(), s.by(), s.bz(), s.block, s.rotation)) placed++;
                else blocked++;
            }
            sealDoor(w, true);
            log("map: spot blocks %d placed, %d already there, %d cells not free", placed, kept, blocked);
        });
    }

    private void sealDoor(World w, boolean seal) {
        for (Spot door : layout.spots(Type.door)) {
            if (door.block.isEmpty()) continue;
            int n = 0;
            for (int x = 0; x < Math.max(1, door.sx); x++)
                for (int y = 0; y < Math.max(1, door.sy); y++)
                    for (int z = 0; z < Math.max(1, door.sz); z++)
                        if (setBlock(w, door.bx() + x, door.by() + y, door.bz() + z, seal ? door.block : "Empty", 0)) n++;
            if (n > 0) log("door: %s %d cells at %s", seal ? "sealed" : "opened", n, door.describe());
        }
    }

    private Ref<EntityStore> spawnMarkerItem(Store<EntityStore> store, String item, Vector3d at) {
        Holder<EntityStore> holder = ItemComponent.generateItemDrop(store, new ItemStack(item, 1), at, Rotation3f.IDENTITY, 0f, 0f, 0f);
        if (holder == null) {
            warn("could not create item %s", item);
            return null;
        }
        holder.addComponent(PreventPickup.getComponentType(), PreventPickup.INSTANCE);
        holder.tryRemoveComponent(DespawnComponent.getComponentType());
        holder.addComponent(EntityStore.REGISTRY.getNonSerializedComponentType(), NonSerialized.get());
        return store.addEntity(holder, AddReason.SPAWN);
    }

    private void clearEntities(Store<EntityStore> store) {
        for (Ref<EntityStore> r : keyEntities.values()) if (r.isValid()) store.removeEntity(r, RemoveReason.REMOVE);
        keyEntities.clear();
        for (Thrown t : thrown) if (t.ref().isValid()) store.removeEntity(t.ref(), RemoveReason.REMOVE);
        thrown.clear();
        for (Ref<EntityStore> r : batsSpawned) if (r.isValid()) store.removeEntity(r, RemoveReason.REMOVE);
        batsSpawned.clear();
    }


    static int blockIdAt(World world, int x, int y, int z) {
        Ref<ChunkStore> ref = world.getChunkStore().getChunkSectionReferenceAtBlock(x, y, z);
        BlockSection s = ref != null && ref.isValid() ? world.getChunkStore().getStore().getComponent(ref, BlockSection.getComponentType()) : null;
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
        boolean set = BlockOperations.setBlock(world.getChunkStore(), section, x, y, z, id, type, rotation, FillerBlockUtil.NO_FILLER, SetBlockSettings.NONE);
        if (set) SurvivalEvents.fire(new SurvivalEvents.BlockChangedEvent(x, y, z, blockId));
        return set;
    }

    private static boolean setBlockIfFree(World world, int x, int y, int z, String blockId, int rotation) {
        String here = blockAt(world, x, y, z);
        if (here == null || !(here.equals("Empty") || here.equals(blockId))) return false;
        return !here.equals(blockId) && setBlock(world, x, y, z, blockId, rotation);
    }

    static CompletableFuture<Void> withChunks(World world, List<int[]> cells, Runnable then) {
        Set<Long> columns = new LinkedHashSet<>();
        for (int[] c : cells) columns.add(ChunkUtil.indexChunkFromBlock(c[0], c[2]));
        CompletableFuture<?>[] loads = columns.stream()
                .map(col -> world.getChunkStore().getChunkReferenceAsync(col, GetChunkFlags.SET_TICKING)
                        .thenCompose(r -> BoxReader.loadSections(world, ChunkUtil.xOfChunkIndex(col), ChunkUtil.zOfChunkIndex(col), 0, ChunkUtil.HEIGHT_MINUS_1)))
                .toArray(CompletableFuture[]::new);
        return CompletableFuture.allOf(loads).thenRunAsync(then, world);
    }


    private void kit(Store<EntityStore> store, Ref<EntityStore> ref) {
        if (config.clearInventory) clearInventory(store, ref);
        InventoryComponent.Hotbar hotbar = store.getComponent(ref, InventoryComponent.Hotbar.getComponentType());
        if (hotbar == null) {
            give(store, ref, config.torchItem, 1);
            return;
        }
        hotbar.getInventory().setItemStackForSlot((short) 0, new ItemStack(config.torchItem, 1));
        hotbar.setActiveSlot((byte) 0, ref, store);
    }

    private static void refill(Store<EntityStore> store, Ref<EntityStore> ref) {
        EntityStatMap stats = store.getComponent(ref, EntityStatMap.getComponentType());
        if (stats == null) return;
        stats.maximizeStatValue(DefaultEntityStatTypes.getHealth());
        stats.maximizeStatValue(DefaultEntityStatTypes.getStamina());
    }

    private void matchPlayerSetup(Store<EntityStore> store, Ref<EntityStore> ref, PlayerRef playerRef, boolean on) {
        Player player = store.getComponent(ref, Player.getComponentType());
        if (player == null) return;
        PlayerState ps = state(playerRef.getUuid());
        if (on) {
            if (ps.modeBefore == null) ps.modeBefore = player.getGameMode();
            GameMode mode = GameMode.valueOf(config.matchGameMode);
            if (player.getGameMode() != mode) Player.setGameMode(ref, mode, store);
            setVanillaHud(playerRef, config.matchHud);
        } else {
            if (ps.modeBefore != null && player.getGameMode() != ps.modeBefore) Player.setGameMode(ref, ps.modeBefore, store);
            ps.modeBefore = null;
            player.getHudManager().resetVisibleHudComponents(playerRef);
        }
    }

    private static void setVanillaHud(PlayerRef playerRef, String components) {
        Ref<EntityStore> ref = playerRef.getReference();
        if (ref == null || !ref.isValid()) return;
        Player player = ref.getStore().getComponent(ref, Player.getComponentType());
        if (player == null) return;
        Set<HudComponent> shown = EnumSet.noneOf(HudComponent.class);
        for (String c : components.split(",")) if (!c.isBlank()) shown.add(HudComponent.valueOf(c.trim()));
        player.getHudManager().setVisibleHudComponents(playerRef, shown);
    }

    static void clearInventory(Store<EntityStore> store, Ref<EntityStore> ref) {
        for (var type : List.of(InventoryComponent.Hotbar.getComponentType(), InventoryComponent.Storage.getComponentType(),
                InventoryComponent.Utility.getComponentType(), InventoryComponent.Armor.getComponentType())) {
            InventoryComponent inv = store.getComponent(ref, type);
            if (inv != null) inv.getInventory().clear();
        }
    }

    static boolean give(Store<EntityStore> store, Ref<EntityStore> ref, String item, int count) {
        var inv = InventoryComponent.getCombined(store, ref, InventoryComponent.HOTBAR_FIRST);
        return inv != null && inv.addItemStack(new ItemStack(item, count)).succeeded();
    }

    private static void giveReward(Store<EntityStore> store, Ref<EntityStore> ref, String item) {
        InventoryComponent.Armor armor = store.getComponent(ref, InventoryComponent.Armor.getComponentType());
        ItemStack stack = new ItemStack(item, 1);
        if (armor != null && item.startsWith("Armor_") && armor.getInventory().canAddItemStack(stack)) {
            armor.getInventory().addItemStack(stack);
            return;
        }
        give(store, ref, item, 1);
    }

    private static boolean matches(ItemStack stack, String globs) {
        return stack != null && !stack.isEmpty() && SensesConfig.matchesAny(stack.getItemId(), globs);
    }


    private void tick() {
        World w = world();
        if (w == null) return;
        Store<EntityStore> store = w.getEntityStore().getStore();
        long now = System.nanoTime();
        if (match.state() == State.RUNNING || match.state() == State.INTRO) tickMatch(w, store, now);
        if (match.state() == State.ENDED && endAtNanos != 0 && now >= endAtNanos) reset("end screen over", true);
        tickThrown(w, store, now);
        if (!overlay.isEmpty() && now >= nextOverlayNanos) {
            nextOverlayNanos = now + 1_000_000_000L;
            drawOverlay(w, store);
        }
    }

    private void tickMatch(World w, Store<EntityStore> store, long now) {
        UUID uuid = match.player();
        PlayerRef playerRef = uuid == null ? null : Universe.get().getPlayer(uuid);
        Ref<EntityStore> ref = playerRef == null ? null : playerRef.getReference();
        if (ref == null || !ref.isValid() || !w.getWorldConfig().getUuid().equals(playerRef.getWorldUuid())) {
            reset("the player left the survival world", false);
            return;
        }
        PlayerState ps = state(uuid);
        trackTorch(store, ref, uuid, ps);
        if (match.state() != State.RUNNING) return;

        Vector3d pos = position(store, ref);
        if (pos == null) return;
        if (ps.hiddenIn != null) holdHidden(store, ref, w, uuid, ps, pos);
        else keepInBounds(store, ref, w, playerRef, ps, pos, now);

        if (now >= nextMarkerNanos) {
            nextMarkerNanos = now + (long) (config.markerEverySeconds * 1e9);
            for (Spot key : match.remainingKeys()) particle(store, config.keyParticle, new Vector3d(key.x, key.y + 0.4, key.z), color(config.hintColorKey), 48);
        }
        if (config.hintRange > 0 && now >= nextHintNanos) {
            nextHintNanos = now + (long) (config.hintEverySeconds * 1e9);
            hints(store, ref, pos);
        }
        if (config.guideRange > 0 && now >= nextGuideNanos) {
            nextGuideNanos = now + (long) (config.guideEverySeconds * 1e9);
            guide(w, store, ref, pos);
        }
        for (Spot secret : layout.spots(Type.secret)) {
            if (!secretsUsed.contains(secret) && secret.distanceTo(pos.x, pos.y, pos.z) <= radius(secret, config.secretRadius)) {
                secretsUsed.add(secret);
                for (String item : config.rewardItems.split(",")) if (!item.isBlank()) giveReward(store, ref, item.trim());
                log("secret: %s found the secret room at %s; reward %s", playerRef.getUsername(), secret.describe(), config.rewardItems);
                end(Outcome.BOSS_UNLOCKED, "secret room");
                return;
            }
        }
        for (Spot roost : layout.spots(Type.bats)) {
            if (roost.distanceTo(pos.x, pos.y, pos.z) > radius(roost, config.batsRadius)) continue;
            if (batsUntil.getOrDefault(roost, 0L) > now) continue;
            batsUntil.put(roost, now + (long) (config.batsCooldownSeconds * 1e9));
            disturbBats(w, store, roost, uuid);
        }
        hunter.tick(w, store, (now - startNanos) / 1e9);
        updateStatus(uuid, ps);
        if (ps.hud != null && ps.hiddenIn == null) ps.hud.hint(aimHint(store, ref));
    }

    private void hints(Store<EntityStore> store, Ref<EntityStore> ref, Vector3d pos) {
        List<Ref<EntityStore>> viewer = List.of(ref);
        int shown = 0;
        for (Spot s : interactables()) {
            if (s.distanceTo(pos.x, pos.y, pos.z) > config.hintRange) continue;
            String hex = switch (s.type) {
                case hide -> config.hintColorHide;
                case key -> config.hintColorKey;
                case throwable -> config.hintColorThrowable;
                case door -> config.hintColorDoor;
                default -> "";
            };
            if (hex.isBlank()) continue;
            Vector3d at = switch (s.type) {
                case hide -> new Vector3d(s.x - Math.sin(s.yaw) * 0.65, s.y + (s.low() ? 0.6 : 1.1), s.z - Math.cos(s.yaw) * 0.65);
                case door -> new Vector3d(s.bx() + Math.max(1, s.sx) / 2.0, s.y + 1, s.bz() + Math.max(1, s.sz) / 2.0);
                default -> new Vector3d(s.x, s.y + 0.3, s.z);
            };
            ParticleUtil.spawnParticleEffect(config.hintParticle, at, 0f, 0f, 0f, 1f, color(hex), viewer, store);
            shown++;
        }
        if (config.debug && shown != lastHints) log("hint: %d glints within %.0f blocks", shown, config.hintRange);
        lastHints = shown;
    }

    private int lastHints = -1;

    private static Color color(String hex) {
        int rgb = Integer.parseInt(hex.trim().replace("#", ""), 16);
        return new Color((byte) (rgb >> 16), (byte) (rgb >> 8), (byte) rgb);
    }

    private void guide(World w, Store<EntityStore> store, Ref<EntityStore> ref, Vector3d pos) {
        Spot near = null;
        for (Spot k : match.remainingKeys()) if (near == null || k.distanceTo(pos.x, pos.y, pos.z) < near.distanceTo(pos.x, pos.y, pos.z)) near = k;
        if (near == null || near.distanceTo(pos.x, pos.y, pos.z) > config.guideRange) return;
        long t0 = System.nanoTime();
        int[] from = {(int) Math.floor(pos.x), (int) Math.floor(pos.y + 0.2), (int) Math.floor(pos.z)};
        List<int[]> path = KeyGuide.path(KeyGuide.cells(w, config.doorBlocks), from, new int[]{near.bx(), near.by(), near.bz()}, config.guideMaxNodes);
        if (config.debug) log("guide: %s to %s, %.1f ms", path == null ? "no path" : path.size() + " steps", near.describe(), (System.nanoTime() - t0) / 1e6);
        if (path == null) return;
        List<Ref<EntityStore>> viewer = List.of(ref);
        Color tint = color(config.hintColorKey);
        for (int i = config.guideSpacing; i < Math.min(path.size(), config.guideLength + 1); i += config.guideSpacing) {
            int[] c = path.get(i);
            ParticleUtil.spawnParticleEffect(config.guideParticle, new Vector3d(c[0] + 0.5, c[1] + 0.2, c[2] + 0.5), 0f, 0f, 0f, 1f, tint, viewer, store);
        }
    }

    private void keepInBounds(Store<EntityStore> store, Ref<EntityStore> ref, World w, PlayerRef playerRef, PlayerState ps, Vector3d pos, long now) {
        if (nav == null || config.oobSeconds <= 0) return;
        int x = (int) Math.floor(pos.x) - config.mapOriginX, y = (int) Math.floor(pos.y + 0.05) - config.mapOriginY, z = (int) Math.floor(pos.z) - config.mapOriginZ;
        if (nav.has(x, y, z) || nav.has(x, y - 1, z) || nav.has(x, y + 1, z)) {
            ps.lastSafe = pos;
            ps.offNavSince = 0;
            return;
        }
        MovementStatesComponent movement = store.getComponent(ref, MovementStatesComponent.getComponentType());
        if (movement == null || !movement.getMovementStates().onGround) return;
        if (ps.offNavSince == 0) {
            ps.offNavSince = now;
            return;
        }
        if (now - ps.offNavSince < config.oobSeconds * 1e9) return;
        ps.offNavSince = 0;
        Spot start = layout.first(Type.start);
        Vector3d back = ps.lastSafe != null ? ps.lastSafe : start == null ? null : new Vector3d(start.x, start.y, start.z);
        if (back == null) return;
        HeadRotation head = store.getComponent(ref, HeadRotation.getComponentType());
        teleport(store, ref, w, back.x, back.y, back.z, head == null ? 0f : head.getRotation().yaw(), 0f);
        if (ps.hud != null) ps.hud.hint("You can't go there.");
        log("bounds: %s stood at %.1f %.1f %.1f, off the nav map; back to %.1f %.1f %.1f", playerRef.getUsername(), pos.x, pos.y, pos.z, back.x, back.y, back.z);
    }

    private void trackTorch(Store<EntityStore> store, Ref<EntityStore> ref, UUID uuid, PlayerState ps) {
        InventoryComponent.Utility utility = store.getComponent(ref, InventoryComponent.Utility.getComponentType());
        boolean lit = matches(InventoryComponent.getItemInHand(store, ref), config.torchItems)
                || (utility != null && matches(utility.getActiveItem(), config.torchItems));
        if (lit == ps.torchLit) return;
        ps.torchLit = lit;
        log("torch: %s %s", uuid, lit ? "lit" : "out");
        SurvivalEvents.fire(new SurvivalEvents.TorchEvent(uuid, lit));
    }

    private void updateStatus(UUID uuid, PlayerState ps) {
        if (ps.hud == null) return;
        String keys = "Keys " + match.keysFound() + "/" + match.keysNeeded() + (match.doorUnlocked() ? "  -  the old door opens" : "");
        ps.hud.status(match.state() == State.RUNNING, keys, ps.torchLit ? "Torch lit" : "Torch out");
    }

    private String aimHint(Store<EntityStore> store, Ref<EntityStore> ref) {
        Spot s = target(store, ref);
        if (s == null) return "";
        return switch (s.type) {
            case hide -> "F  hide in the " + (s.kind.isEmpty() ? "hiding spot" : s.kind.equals("crawl") ? "crawlspace" : s.kind);
            case key -> "F  take the key";
            case throwable -> "F  pick it up (right click to throw)";
            case door -> match.doorUnlocked() ? "F  open the old door" : "The old door is locked (" + match.keysFound() + "/" + match.keysNeeded() + " keys)";
            default -> "";
        };
    }


    void interact(UUID uuid, String via) {
        onWorld(() -> {
            if (!uuid.equals(match.player()) || match.state() != State.RUNNING) return;
            PlayerState ps = state(uuid);
            long nowMs = System.currentTimeMillis();
            if (nowMs - ps.lastInteract < config.interactCooldownMillis) return;
            ps.lastInteract = nowMs;
            PlayerRef playerRef = Universe.get().getPlayer(uuid);
            World w = world();
            if (playerRef == null || w == null) return;
            Ref<EntityStore> ref = playerRef.getReference();
            if (ref == null || !ref.isValid()) return;
            Store<EntityStore> store = w.getEntityStore().getStore();
            if (ps.hiddenIn != null) {
                unhide(uuid, "F");
                return;
            }
            Spot s = target(store, ref);
            if (config.debug) log("interact: %s pressed F via %s -> %s", playerRef.getUsername(), via, s == null ? "nothing" : s.describe());
            if (s == null) return;
            switch (s.type) {
                case hide -> hide(store, ref, w, playerRef, ps, s);
                case key -> takeKey(store, ref, playerRef, s);
                case throwable -> pickUp(w, store, ref, playerRef, s);
                case door -> useOldDoor(w, store, playerRef, s);
                default -> {}
            }
        });
    }

    private List<Spot> interactables() {
        List<Spot> out = new ArrayList<>(layout.spots(Type.hide));
        out.addAll(match.remainingKeys());
        out.addAll(throwablesLeft);
        out.addAll(layout.spots(Type.door));
        return out;
    }

    private Spot target(Store<EntityStore> store, Ref<EntityStore> ref) {
        Vector3d pos = position(store, ref);
        HeadRotation head = store.getComponent(ref, HeadRotation.getComponentType());
        if (pos == null || head == null) return null;
        double eye = ModelComponent.getEyeHeight(ref, store);
        Vector3d dir = Transform.getDirection(head.getRotation().pitch(), head.getRotation().yaw());
        return MapLayout.pickTarget(interactables(), pos.x, pos.y + eye, pos.z, dir.x, dir.y, dir.z,
                config.interactRange, config.interactAimRadius);
    }

    boolean claimsBlock(UUID uuid, int x, int y, int z) {
        if (!playing(uuid)) return false;
        for (Spot s : interactables()) if (s.type != Type.door && s.distanceTo(x + 0.5, y, z + 0.5) <= 1.5) return true;
        return false;
    }

    boolean playing(UUID uuid) {
        return uuid.equals(match.player()) && match.state() == State.RUNNING;
    }

    boolean isOldDoor(int x, int y, int z) {
        for (Spot s : layout.spots(Type.door)) {
            if (x >= s.bx() && x < s.bx() + Math.max(1, s.sx) && y >= s.by() && y < s.by() + Math.max(1, s.sy)
                    && z >= s.bz() && z < s.bz() + Math.max(1, s.sz)) return true;
        }
        return false;
    }

    boolean hunterHit(UUID player, Ref<EntityStore> source) {
        Ref<EntityStore> h = hunter.hunter();
        if (h == null || !h.equals(source) || !player.equals(match.player()) || match.state() != State.RUNNING) return false;
        return hunter.onHit(player, hideSpot(player) != null);
    }


    private void hide(Store<EntityStore> store, Ref<EntityStore> ref, World w, PlayerRef playerRef, PlayerState ps, Spot spot) {
        UUID uuid = playerRef.getUuid();
        for (Map.Entry<UUID, PlayerState> e : players.entrySet()) {
            if (spot.equals(e.getValue().hiddenIn)) {
                playerRef.sendMessage(Message.raw("Someone is already hiding there."));
                return;
            }
        }
        Vector3d pos = position(store, ref);
        HeadRotation head = store.getComponent(ref, HeadRotation.getComponentType());
        ps.hideFrom = pos;
        ps.hideFromYaw = head == null ? 0f : head.getRotation().yaw();
        ps.hiddenIn = spot;
        Vector3d body = hideBody(spot);
        teleport(store, ref, w, body.x, body.y, body.z, spot.yaw, 0f);
        lockMovement(store, ref, playerRef, true);
        Player player = store.getComponent(ref, Player.getComponentType());
        if (player != null) player.executeBlockDamage = false;
        peekCamera(playerRef, spot);
        if (ps.hud != null) ps.hud.hint("Hidden in the " + spot.kind + ".  Jump or crouch to come out.");
        log("hide: %s hides in the %s at %s", playerRef.getUsername(), spot.kind, spot.describe());
        SurvivalEvents.fire(new SurvivalEvents.HideEvent(uuid, spot, true));
    }

    private void holdHidden(Store<EntityStore> store, Ref<EntityStore> ref, World w, UUID uuid, PlayerState ps, Vector3d pos) {
        MovementStatesComponent movement = store.getComponent(ref, MovementStatesComponent.getComponentType());
        MovementStates ms = movement == null ? null : movement.getMovementStates();
        if (config.hideLeaveOnJump && ms != null && ms.jumping) {
            unhide(uuid, "jump");
            return;
        }
        Spot s = ps.hiddenIn;
        Vector3d body = hideBody(s);
        if (Math.hypot(pos.x - body.x, pos.z - body.z) > config.hideDrift || Math.abs(pos.y - body.y) > 1.5) {
            teleport(store, ref, w, body.x, body.y, body.z, s.yaw, 0f);
        }
    }

    void leaveHiding(UUID uuid, String why) {
        onWorld(() -> {
            PlayerState ps = players.get(uuid);
            if (ps == null || ps.hiddenIn == null || System.currentTimeMillis() - ps.lastInteract < config.hideLeaveGraceMillis) return;
            unhide(uuid, why);
        });
    }

    void unhide(UUID uuid, String why) {
        if (uuid == null) return;
        PlayerState ps = players.get(uuid);
        if (ps == null || ps.hiddenIn == null) return;
        Spot spot = ps.hiddenIn;
        ps.hiddenIn = null;
        PlayerRef playerRef = Universe.get().getPlayer(uuid);
        World w = world();
        Ref<EntityStore> ref = playerRef == null ? null : playerRef.getReference();
        if (ref != null && ref.isValid() && w != null) {
            Store<EntityStore> store = w.getEntityStore().getStore();
            lockMovement(store, ref, playerRef, false);
            Player player = store.getComponent(ref, Player.getComponentType());
            if (player != null) player.executeBlockDamage = true;
            CameraManager camera = store.getComponent(ref, CameraManager.getComponentType());
            if (camera != null) camera.resetCamera(playerRef);
            if (ps.hideFrom != null) teleport(store, ref, w, ps.hideFrom.x, ps.hideFrom.y, ps.hideFrom.z, ps.hideFromYaw, 0f);
            if (ps.hud != null) ps.hud.hint("");
        }
        log("hide: %s left the %s (%s)", uuid, spot.kind, why);
        SurvivalEvents.fire(new SurvivalEvents.HideEvent(uuid, spot, false));
    }

    private static void lockMovement(Store<EntityStore> store, Ref<EntityStore> ref, PlayerRef playerRef, boolean lock) {
        MovementManager mm = store.getComponent(ref, MovementManager.getComponentType());
        if (mm == null) return;
        if (lock) {
            MovementSettings s = mm.getSettings();
            s.baseSpeed = 0f;
            s.climbSpeed = 0f;
            s.climbSpeedLateral = 0f;
            s.collisionExpulsionForce = 0f;
        } else {
            mm.applyDefaultSettings();
        }
        mm.update(playerRef.getPacketHandler());
    }

    void freeze(UUID uuid, boolean frozen) {
        PlayerRef playerRef = Universe.get().getPlayer(uuid);
        Ref<EntityStore> ref = playerRef == null ? null : playerRef.getReference();
        if (ref != null && ref.isValid()) lockMovement(ref.getStore(), ref, playerRef, frozen);
    }

    void fadeOut(UUID uuid, double seconds) {
        PlayerState ps = players.get(uuid);
        if (ps != null && ps.hud != null) fadeTo(ps.hud, SurvivalHud.MAX_FADE, seconds, 0);
    }

    SurvivalHud hud(UUID uuid, boolean create) {
        PlayerState ps = create ? state(uuid) : players.get(uuid);
        if (ps == null) return null;
        if (ps.hud == null && create) {
            PlayerRef p = Universe.get().getPlayer(uuid);
            Ref<EntityStore> ref = p == null ? null : p.getReference();
            Player player = ref == null || !ref.isValid() ? null : ref.getStore().getComponent(ref, Player.getComponentType());
            if (player == null) return null;
            ps.hud = new SurvivalHud(p);
            player.getHudManager().addCustomHud(p, ps.hud);
        }
        return ps.hud;
    }

    private Vector3d hideBody(Spot spot) {
        return new Vector3d(spot.x - Math.sin(spot.yaw) * config.hidePeekForward, spot.y, spot.z - Math.cos(spot.yaw) * config.hidePeekForward);
    }

    private void peekCamera(PlayerRef playerRef, Spot spot) {
        double peek = spot.low() ? config.hidePeekLow : config.hidePeekHigh;
        ServerCameraSettings s = new ServerCameraSettings();
        s.attachedToType = AttachedToType.LocalPlayer;
        s.isFirstPerson = true;
        s.positionType = PositionType.AttachedToPlusOffset;
        s.positionOffset = new Position(0, peek, 0);
        s.rotationType = RotationType.Custom;
        s.rotation = new Direction(spot.yaw, (float) Math.toRadians(config.hidePeekPitchDegrees), 0f);
        s.allowPitchControls = false;
        s.hideHeldItem = true;
        s.positionLerpSpeed = 0.3f;
        s.rotationLerpSpeed = 0.3f;
        s.displayCursor = false;
        s.skipCharacterPhysics = false;
        playerRef.getPacketHandler().writeNoCache(new SetServerCamera(ClientCameraView.Custom, true, s));
    }


    private void takeKey(Store<EntityStore> store, Ref<EntityStore> ref, PlayerRef playerRef, Spot key) {
        if (!match.pickKey(key)) return;
        Ref<EntityStore> marker = keyEntities.remove(key);
        if (marker != null && marker.isValid()) store.removeEntity(marker, RemoveReason.REMOVE);
        give(store, ref, config.keyItem, 1);
        Vector3d at = new Vector3d(key.x, key.y, key.z);
        log("key: %s picked key %d/%d at %s", playerRef.getUsername(), match.keysFound(), match.keysNeeded(), key.describe());
        noise(world(), at, config.keyNoise, NoiseSource.KEY, playerRef.getUuid());
        SurvivalEvents.fire(new SurvivalEvents.KeyEvent(playerRef.getUuid(), match.keysFound(), match.keysNeeded(), at));
        title(playerRef, Message.raw("Key " + match.keysFound() + " of " + match.keysNeeded()),
                Message.raw(match.doorUnlocked() ? "Now find the old door." : "One more is hidden somewhere."), false);
    }

    private void pickUp(World w, Store<EntityStore> store, Ref<EntityStore> ref, PlayerRef playerRef, Spot spot) {
        String item = spot.block.isEmpty() ? spot.kind : spot.block;
        if (item.isEmpty()) return;
        String here = blockAt(w, spot.bx(), spot.by(), spot.bz());
        if (item.equals(here)) setBlock(w, spot.bx(), spot.by(), spot.bz(), "Empty", 0);
        throwablesLeft.remove(spot);
        give(store, ref, item, 1);
        log("throwable: %s picked up %s at %s", playerRef.getUsername(), item, spot.describe());
    }

    private void useOldDoor(World w, Store<EntityStore> store, PlayerRef playerRef, Spot door) {
        Vector3d at = new Vector3d(door.bx() + door.sx / 2.0, door.y + 1, door.bz() + door.sz / 2.0);
        if (!match.doorUnlocked()) {
            sound(store, config.doorLockedSound, at);
            log("door: %s tried the locked old door (%d/%d keys)", playerRef.getUsername(), match.keysFound(), match.keysNeeded());
            if (Universe.get().getPlayer(playerRef.getUuid()) != null)
                playerRef.sendMessage(Message.raw("The old door is locked. Keys " + match.keysFound() + "/" + match.keysNeeded() + "."));
            return;
        }
        sealDoor(w, false);
        sound(store, config.doorUnlockSound, at);
        noise(w, at, config.doorFastNoise, NoiseSource.DOOR, playerRef.getUuid());
        log("door: %s opened the old door with %d keys", playerRef.getUsername(), match.keysFound());
        end(Outcome.ESCAPED, "old door opened");
    }

    void doorUsed(UUID uuid, Vector3d at, String blockId) {
        onWorld(() -> {
            World w = world();
            PlayerRef playerRef = Universe.get().getPlayer(uuid);
            if (w == null || playerRef == null || playerRef.getReference() == null) return;
            Store<EntityStore> store = w.getEntityStore().getStore();
            MovementStatesComponent movement = store.getComponent(playerRef.getReference(), MovementStatesComponent.getComponentType());
            MovementStates ms = movement == null ? new MovementStates() : movement.getMovementStates();
            boolean crouch = ms.crouching || ms.forcedCrouching;
            boolean fast = ms.running || ms.sprinting;
            double range = crouch ? config.doorCrouchNoise : fast ? config.doorFastNoise : config.doorNoise;
            log("noise: %s used %s at %.0f %.0f %.0f (%s, %.0f blocks)", playerRef.getUsername(), blockId, at.x, at.y, at.z,
                    crouch ? "sneaking" : fast ? "fast" : "normal", range);
            noise(w, at, range, NoiseSource.DOOR, uuid);
        });
    }

    void trackThrown(Ref<EntityStore> ref, String item, UUID thrower) {
        Vector3d at = position(ref.getStore(), ref);
        thrown.add(new Thrown(ref, item, thrower, System.nanoTime(), at == null ? new Vector3d() : at, 0));
        log("throw: %s threw %s", thrower, item);
    }

    private void tickThrown(World w, Store<EntityStore> store, long now) {
        for (int i = thrown.size() - 1; i >= 0; i--) {
            Thrown t = thrown.get(i);
            Vector3d p = t.ref().isValid() ? position(store, t.ref()) : null;
            double age = (now - t.startNanos()) / 1e9;
            double dy = p == null ? 0 : p.y - t.last().y;
            boolean landed = p != null && age > 0.15 && (p.distance(t.last()) < 0.03 || (t.lastDy() < -0.01 && dy > -0.005));
            if (p != null && !landed && age < config.throwMaxSeconds) {
                thrown.set(i, new Thrown(t.ref(), t.item(), t.thrower(), t.startNanos(), p, dy));
                continue;
            }
            thrown.remove(i);
            Vector3d at = p == null ? t.last() : p;
            if (t.ref().isValid()) store.removeEntity(t.ref(), RemoveReason.REMOVE);
            sound(store, config.throwBreakSound, at);
            particle(store, config.throwBreakParticle, new Vector3d(at.x, at.y + 0.3, at.z), null, 48);
            log("throw: %s broke at %.1f %.1f %.1f after %.1fs", t.item(), at.x, at.y, at.z, age);
            noise(w, at, config.throwNoise, NoiseSource.THROW, t.thrower());
        }
    }


    private void disturbBats(World w, Store<EntityStore> store, Spot roost, UUID uuid) {
        Vector3d at = new Vector3d(roost.x, roost.y + 1.5, roost.z);
        int n = 0;
        for (int i = 0; i < config.batsCount; i++) {
            Vector3d p = new Vector3d(at.x + random.nextDouble() - 0.5, at.y + random.nextDouble(), at.z + random.nextDouble() - 0.5);
            var spawned = NPCPlugin.get().spawnNPC(store, config.batsRole, null, p, new Rotation3f(0f, (float) (random.nextDouble() * Math.PI * 2), 0f));
            if (spawned != null) {
                Ref<EntityStore> bat = spawned.first();
                store.putComponent(bat, EntityStore.REGISTRY.getNonSerializedComponentType(), NonSerialized.get());
                batsSpawned.add(bat);
                n++;
                HytaleServer.get().getTaskScheduler().schedule(() -> w.execute(() -> {
                    if (bat.isValid()) store.removeEntity(bat, RemoveReason.REMOVE);
                    batsSpawned.remove(bat);
                }), (long) (config.batsSeconds * 1000), TimeUnit.MILLISECONDS);
            }
        }
        sound(store, config.batsSound, at);
        log("bats: disturbed at %s, %d bats", roost.describe(), n);
        noise(w, at, config.batsNoise, NoiseSource.BATS, uuid);
        SurvivalEvents.fire(new SurvivalEvents.BatsEvent(at, uuid));
    }


    public void noise(World w, Vector3d at, double loudness, NoiseSource source, UUID player) {
        if (w == null || loudness <= 0) return;
        if (config.debug) log("noise: %s at %.1f %.1f %.1f, %.0f blocks", source, at.x, at.y, at.z, loudness);
        SurvivalEvents.fire(new SurvivalEvents.NoiseEvent(w.getName(), new Vector3d(at), loudness, source, player));
        Ref<EntityStore> src = null;
        PlayerRef p = player == null ? null : Universe.get().getPlayer(player);
        if (p != null) src = p.getReference();
        hearing.emit(w, new Noise(source.name(), new Vector3d(at), Math.min(4, loudness), loudness, src));
    }


    public boolean toggleOverlay(UUID uuid) {
        if (overlay.remove(uuid)) {
            PlayerState ps = players.get(uuid);
            if (ps != null && ps.hud != null) ps.hud.debug("");
            onWorld(() -> {
                PlayerRef p = Universe.get().getPlayer(uuid);
                PlayerState s = players.get(uuid);
                if (p != null && s != null && s.hud != null && match.player() != uuid && p.getReference() != null) {
                    Player player = p.getReference().getStore().getComponent(p.getReference(), Player.getComponentType());
                    if (player != null) player.getHudManager().removeCustomHud(p, SurvivalHud.KEY);
                    s.hud = null;
                }
            });
            return false;
        }
        overlay.add(uuid);
        return true;
    }

    private static final Map<Type, Color> TYPE_COLOR = Map.of(
            Type.hide, new Color((byte) 60, (byte) 140, (byte) 255),
            Type.key, new Color((byte) 255, (byte) 215, (byte) 0),
            Type.throwable, new Color((byte) 255, (byte) 140, (byte) 40),
            Type.food, new Color((byte) 120, (byte) 220, (byte) 60),
            Type.bats, new Color((byte) 170, (byte) 60, (byte) 220),
            Type.start, new Color((byte) 255, (byte) 255, (byte) 255),
            Type.lobby, new Color((byte) 160, (byte) 160, (byte) 160),
            Type.secret, new Color((byte) 0, (byte) 255, (byte) 220),
            Type.door, new Color((byte) 255, (byte) 40, (byte) 40),
            Type.den, new Color((byte) 120, (byte) 0, (byte) 0));

    private void drawOverlay(World w, Store<EntityStore> store) {
        for (UUID uuid : overlay) {
            PlayerRef p = Universe.get().getPlayer(uuid);
            Ref<EntityStore> ref = p == null ? null : p.getReference();
            if (ref == null || !ref.isValid() || !w.getWorldConfig().getUuid().equals(p.getWorldUuid())) continue;
            Vector3d pos = position(store, ref);
            if (pos == null) continue;
            List<Spot> near = layout.spots.stream().filter(s -> s.distanceTo(pos.x, pos.y, pos.z) <= config.overlayRange)
                    .sorted(Comparator.comparingDouble(s -> s.distanceTo(pos.x, pos.y, pos.z))).toList();
            List<Ref<EntityStore>> viewer = List.of(ref);
            for (Spot s : near) {
                ParticleUtil.spawnParticleEffect(config.overlayParticle, new Vector3d(s.x, s.y + 0.8, s.z), 0f, 0f, 0f, 1f,
                        TYPE_COLOR.get(s.type), viewer, store);
            }
            StringBuilder sb = new StringBuilder();
            Ref<EntityStore> h = hunter.hunter();
            Vector3d hp = h != null && h.isValid() ? position(store, h) : null;
            sb.append(hp == null ? "Hunter: not spawned\n" : String.format("Hunter: %.0f %.0f %.0f, %.0fm away%n", hp.x, hp.y, hp.z, hp.distance(pos)));
            if (hp != null) ParticleUtil.spawnParticleEffect(config.overlayParticle, new Vector3d(hp.x, hp.y + 2.5, hp.z), 0f, 0f, 0f, 1f,
                    TYPE_COLOR.get(Type.den), viewer, store);
            sb.append("Survival layout, ").append(near.size()).append(" spots within ").append((int) config.overlayRange).append(" (nearest first):\n");
            for (Spot s : near.subList(0, Math.min(14, near.size()))) {
                sb.append(String.format("%-9s %-9s %4.1fm  %.0f %.0f %.0f%n", s.type, s.kind, s.distanceTo(pos.x, pos.y, pos.z), s.x, s.y, s.z));
            }
            PlayerState ps = state(uuid);
            if (ps.hud == null) {
                ps.hud = new SurvivalHud(p);
                Player player = store.getComponent(ref, Player.getComponentType());
                if (player != null) player.getHudManager().addCustomHud(p, ps.hud);
            }
            for (Survival.DebugSource source : Survival.debugSources()) {
                String more = source.lines(store, ref, pos);
                if (more != null && !more.isEmpty()) sb.append(more).append('\n');
            }
            ps.hud.debug(sb.toString());
        }
    }


    private static double radius(Spot s, double fallback) {
        return s.radius > 0 ? s.radius : fallback;
    }

    static Vector3d position(Store<EntityStore> store, Ref<EntityStore> ref) {
        TransformComponent t = store.getComponent(ref, TransformComponent.getComponentType());
        return t == null ? null : new Vector3d(t.getPosition());
    }

    private static double distanceTo(Store<EntityStore> store, Ref<EntityStore> ref, Spot s) {
        Vector3d p = position(store, ref);
        return p == null ? Double.MAX_VALUE : s.distanceTo(p.x, p.y, p.z);
    }

    static void teleport(Store<EntityStore> store, Ref<EntityStore> ref, World w, double x, double y, double z, float yaw, float pitch) {
        store.putComponent(ref, Teleport.getComponentType(), Teleport.createForPlayer(w, new Vector3d(x, y, z), new Rotation3f(pitch, yaw, 0f)));
    }

    private static void title(PlayerRef playerRef, Message primary, Message secondary, boolean major) {
        EventTitleUtil.showEventTitleToPlayer(playerRef, primary, secondary, major ? EventTitleStyle.Major : EventTitleStyle.Default,
                null, EventTitleUtil.DEFAULT_DURATION, EventTitleUtil.DEFAULT_FADE_DURATION, EventTitleUtil.DEFAULT_FADE_DURATION);
    }

    private static void sound(Store<EntityStore> store, String id, Vector3d at) {
        if (id == null || id.isBlank()) return;
        int index = SoundEvent.getAssetMap().getIndex(id);
        if (index < 0) return;
        SoundUtil.playSoundEvent3d(index, SoundCategory.SFX, at.x, at.y, at.z, store);
    }

    private static void particle(Store<EntityStore> store, String system, Vector3d at, Color color, double range) {
        if (system == null || system.isBlank()) return;
        List<Ref<EntityStore>> viewers = new ArrayList<>();
        store.getResource(EntityModule.get().getPlayerSpatialResourceType()).getSpatialStructure().collect(at, range, viewers);
        if (!viewers.isEmpty()) ParticleUtil.spawnParticleEffect(system, at, 0f, 0f, 0f, 1f, color, viewers, store);
    }

    boolean isCreative(Store<EntityStore> store, Ref<EntityStore> ref) {
        Player p = store.getComponent(ref, Player.getComponentType());
        return p != null && p.getGameMode() == GameMode.Creative;
    }
}
