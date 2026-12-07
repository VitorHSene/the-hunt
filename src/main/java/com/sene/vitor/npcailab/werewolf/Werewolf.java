package com.sene.vitor.npcailab.werewolf;

import com.hypixel.hytale.component.NonSerialized;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.RemoveReason;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.math.vector.Rotation3f;
import com.hypixel.hytale.server.core.HytaleServer;
import com.hypixel.hytale.server.core.command.system.AbstractCommand;
import com.hypixel.hytale.server.core.entity.movement.MovementStatesComponent;
import com.hypixel.hytale.server.core.modules.entity.EntityModule;
import com.hypixel.hytale.server.core.modules.entity.component.HeadRotation;
import com.hypixel.hytale.server.core.modules.entity.component.Invulnerable;
import com.hypixel.hytale.server.core.modules.entity.component.ModelComponent;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.damage.DeathComponent;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.npc.NPCPlugin;
import com.hypixel.hytale.server.npc.components.NPCComponent;
import com.hypixel.hytale.server.npc.role.support.MarkedEntitySupport;
import com.hypixel.hytale.server.npc.role.support.StateSupport;
import com.sene.vitor.npcailab.Perf;
import com.sene.vitor.npcailab.hearing.NoiseMemory;
import com.sene.vitor.npcailab.survival.Match;
import com.sene.vitor.npcailab.survival.Survival;
import com.sene.vitor.npcailab.survival.SurvivalEvents;
import com.sene.vitor.npcailab.werewolf.components.EntityFilterWolfHidden;
import com.sene.vitor.npcailab.werewolf.components.builders.BuilderActionWolfCatch;
import com.sene.vitor.npcailab.werewolf.components.builders.BuilderActionWolfKill;
import com.sene.vitor.npcailab.werewolf.components.builders.BuilderActionWolfMarkSearched;
import com.sene.vitor.npcailab.werewolf.components.builders.BuilderActionWolfMeter;
import com.sene.vitor.npcailab.werewolf.components.builders.BuilderEntityFilterWolfHidden;
import com.sene.vitor.npcailab.werewolf.components.builders.BuilderSensorWolfDirector;
import com.sene.vitor.npcailab.werewolf.components.builders.BuilderSensorWolfHidden;
import com.sene.vitor.npcailab.werewolf.components.builders.BuilderSensorWolfMeter;
import com.sene.vitor.npcailab.werewolf.components.builders.BuilderSensorWolfReach;
import com.sene.vitor.npcailab.werewolf.components.builders.BuilderSensorWolfRoute;
import com.sene.vitor.npcailab.werewolf.components.builders.BuilderSensorWolfSearchTarget;
import com.sene.vitor.npcailab.werewolf.components.builders.BuilderSensorWolfSight;
import com.sene.vitor.npcailab.werewolf.components.builders.BuilderSensorWolfSuspicion;
import com.sene.vitor.npcailab.werewolf.debug.FxCommand;
import com.sene.vitor.npcailab.werewolf.debug.NavCommand;
import com.sene.vitor.npcailab.werewolf.debug.WolfDebugDraw;
import com.sene.vitor.npcailab.werewolf.director.Director;
import com.sene.vitor.npcailab.werewolf.director.DirectorHooks;
import org.joml.Vector3d;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;

public final class Werewolf {

    private static volatile Werewolf instance;

    public static Werewolf get() {
        return instance;
    }

    private static final double SEEN_MAIN_METER = 0.5;
    private static final double WHERE_LOG_DISTANCE = 1.5;
    private static final long WHERE_LOG_MILLIS = 2000;
    private static final int RECENT_NOISES = 10;
    private static final long JUST_CAUGHT_MILLIS = 5000;

    private final HytaleLogger logger;
    private final Path configFile;
    private volatile WerewolfConfig config;
    private final WolfNav nav;
    private Director director = new Director(DirectorHooks.NONE);
    private Ref<EntityStore> wolf;
    private Vector3d fakePlayer;
    private long lastTickNanos;
    private long lastWhereMillis;
    private Vector3d lastWhere;

    public Werewolf(JavaPlugin plugin) {
        instance = this;
        this.logger = plugin.getLogger();
        this.configFile = plugin.getDataDirectory().resolve("werewolf.properties");
        this.config = WerewolfConfig.load(configFile);
        this.nav = new WolfNav(this);
        NPCPlugin npc = NPCPlugin.get();
        npc.registerCoreComponentType(BuilderSensorWolfSight.TYPE, BuilderSensorWolfSight::new);
        npc.registerCoreComponentType(BuilderSensorWolfRoute.TYPE, BuilderSensorWolfRoute::new);
        npc.registerCoreComponentType(BuilderSensorWolfReach.TYPE, BuilderSensorWolfReach::new);
        npc.registerCoreComponentType(BuilderSensorWolfHidden.TYPE, BuilderSensorWolfHidden::new);
        npc.registerCoreComponentType(BuilderSensorWolfDirector.TYPE, BuilderSensorWolfDirector::new);
        npc.registerCoreComponentType(BuilderSensorWolfSearchTarget.TYPE, BuilderSensorWolfSearchTarget::new);
        npc.registerCoreComponentType(BuilderActionWolfMarkSearched.TYPE, BuilderActionWolfMarkSearched::new);
        npc.registerCoreComponentType(BuilderActionWolfCatch.TYPE, BuilderActionWolfCatch::new);
        npc.registerCoreComponentType(BuilderActionWolfMeter.TYPE, BuilderActionWolfMeter::new);
        npc.registerCoreComponentType(BuilderActionWolfKill.TYPE, BuilderActionWolfKill::new);
        npc.registerCoreComponentType(BuilderEntityFilterWolfHidden.TYPE, BuilderEntityFilterWolfHidden::new);
        npc.registerCoreComponentType(BuilderSensorWolfMeter.TYPE, BuilderSensorWolfMeter::new);
        npc.registerCoreComponentType(BuilderSensorWolfSuspicion.TYPE, BuilderSensorWolfSuspicion::new);
        listenForClues();
        Survival.registerHunter("werewolf", () -> new WerewolfHunter(this));
        plugin.getEntityStoreRegistry().registerSystem(new WolfRemovalLog(this));
        HytaleServer.get().getTaskScheduler().scheduleAtFixedRate(() -> {
            World w = Survival.world();
            if (w != null) w.execute(this::tick);
        }, 1000, (long) (config.directorEverySeconds * 1000), TimeUnit.MILLISECONDS);
        HytaleServer.get().getTaskScheduler().scheduleAtFixedRate(() -> {
            World w = Survival.world();
            Ref<EntityStore> ref = wolf();
            if (w != null) w.execute(() -> {
                Store<EntityStore> store = w.getEntityStore().getStore();
                boolean alive = ref != null && ref.isValid();
                String state = alive ? stateOf(store, ref) : null;
                long started = Perf.start();
                int step = alive ? footsteps.tick(config, store, ref, config.stepsEverySeconds, state) : 0;
                dread.tick(store, alive ? ref : null, state, step);
                Perf.stop("WolfFx", started);
            });
        }, 1000, (long) (config.stepsEverySeconds * 1000), TimeUnit.MILLISECONDS);
        HytaleServer.get().getTaskScheduler().scheduleAtFixedRate(() -> {
            World w = Survival.world();
            Ref<EntityStore> ref = wolf();
            if (w != null && ref != null) w.execute(() -> {
                long started = Perf.start();
                if (ref.isValid()) debugDraw.draw(this, w.getEntityStore().getStore(), ref, WolfMind.of(ref));
                Perf.stop("DebugDraw", started);
            });
        }, 1000, (long) (config.debugEverySeconds * 1000), TimeUnit.MILLISECONDS);
    }

    public WerewolfConfig config() { return config; }
    public WolfNav nav() { return nav; }
    final WolfDebugDraw debugDraw = new WolfDebugDraw();
    private final WolfFootsteps footsteps = new WolfFootsteps();
    private final WolfDread dread = new WolfDread(this);
    public WolfDread dread() { return dread; }
    public Director director() { return director; }
    public Ref<EntityStore> wolf() { return wolf != null && wolf.isValid() ? wolf : null; }
    boolean isWolf(Ref<EntityStore> ref) { return ref.equals(wolf); }

    public String reload() {
        config = WerewolfConfig.load(configFile);
        return "Reloaded " + configFile.getFileName() + "; /sv nav rebuild applies a new body.";
    }

    public AbstractCommand[] commands() {
        return new AbstractCommand[]{new NavCommand(this), new WolfCommand(this), new FxCommand(this)};
    }


    void spawn(Store<EntityStore> store, Vector3d at, float yaw) {
        spawn(store, at, yaw, config.role);
    }

    void spawn(Store<EntityStore> store, Vector3d at, float yaw, String role) {
        despawn(store);
        nav.holdMap(true).thenRunAsync(() -> spawnNow(store, at, yaw, role), store.getExternalData().getWorld());
    }

    private void spawnNow(Store<EntityStore> store, Vector3d at, float yaw, String role) {
        var spawned = NPCPlugin.get().spawnNPC(store, role, null, at, new Rotation3f(0f, yaw, 0f));
        if (spawned == null) {
            warn("could not spawn role %s", role);
            return;
        }
        wolf = spawned.first();
        store.putComponent(wolf, Invulnerable.getComponentType(), Invulnerable.INSTANCE);
        store.putComponent(wolf, EntityStore.REGISTRY.getNonSerializedComponentType(), NonSerialized.get());
        director = new Director(DirectorHooks.NONE);
        clues.clear();
        lastWhere = null;
        log("spawned %s at %.1f %.1f %.1f", role, at.x, at.y, at.z);
        log("footsteps: %s", footsteps(store, wolf));
        log("fx assets: %s", dread.assets());
    }

    void despawn(Store<EntityStore> store) {
        if (wolf != null && wolf.isValid()) {
            WolfMind.forget(wolf);
            store.removeEntity(wolf, RemoveReason.REMOVE);
            log("despawned");
            nav.holdMap(false);
        }
        wolf = null;
    }

    void catchPlayer(UUID uuid) {
        World w = Survival.world();
        if (w == null) {
            Survival.caught(uuid);
            return;
        }
        w.execute(() -> {
            PlayerRef p = Universe.get().getPlayer(uuid);
            Ref<EntityStore> ref = p == null ? null : p.getReference();
            if (ref == null || !ref.isValid()) Survival.caught(uuid);
            else catchPlayer(w.getEntityStore().getStore(), wolf(), ref);
        });
    }

    public void catchPlayer(Store<EntityStore> store, Ref<EntityStore> wolf, Ref<EntityStore> player) {
        if (player == null || !player.isValid()) return;
        PlayerRef p = store.getComponent(player, PlayerRef.getComponentType());
        if (p == null) return;
        UUID uuid = p.getUuid();
        WolfJumpscare.play(this, store, wolf, player, () -> Survival.caught(uuid));
    }

    private final List<Ref<EntityStore>> prey = new ArrayList<>();

    void spawnPrey(Store<EntityStore> store, Vector3d at, String role) {
        var spawned = NPCPlugin.get().spawnNPC(store, role, null, at, new Rotation3f(0f, 0f, 0f));
        if (spawned == null) {
            warn("could not spawn role %s", role);
            return;
        }
        prey.add(spawned.first());
        store.putComponent(spawned.first(), EntityStore.REGISTRY.getNonSerializedComponentType(), NonSerialized.get());
        if (role.equals(EntityFilterWolfHidden.TEST_ROLE))
            store.putComponent(spawned.first(), Invulnerable.getComponentType(), Invulnerable.INSTANCE);
        log("prey %s spawned at %.1f %.1f %.1f", role, at.x, at.y, at.z);
    }

    private void logPreyDeaths(Store<EntityStore> store) {
        prey.removeIf(r -> {
            boolean dead = !r.isValid() || store.getArchetype(r).contains(DeathComponent.getComponentType());
            if (dead) log("prey caught: %s", r.isValid() ? "dead at " + position(store, r) : "removed");
            return dead;
        });
    }

    void despawnPrey(Store<EntityStore> store) {
        for (Ref<EntityStore> r : prey) if (r.isValid()) store.removeEntity(r, RemoveReason.REMOVE);
        prey.clear();
        List<Ref<EntityStore>> near = new ArrayList<>();
        store.getResource(EntityModule.get().getEntitySpatialResourceType())
                .getSpatialStructure().collect(new Vector3d(1080, 60, 330), 200, near);
        for (Ref<EntityStore> r : near) {
            var npc = r.isValid() ? store.getComponent(r, NPCComponent.getComponentType()) : null;
            if (npc != null && npc.getRoleName().startsWith("Werewolf_Test_Prey")) {
                store.removeEntity(r, RemoveReason.REMOVE);
                log("prey: removed a leftover %s", npc.getRoleName());
            }
        }
    }

    void setFakePlayer(Vector3d at) {
        fakePlayer = at;
    }

    Vector3d player(Store<EntityStore> store) {
        UUID uuid = Survival.matchPlayer();
        if (uuid != null && Survival.state() == Match.State.RUNNING) {
            PlayerRef p = Universe.get().getPlayer(uuid);
            Ref<EntityStore> ref = p == null ? null : p.getReference();
            if (ref != null && ref.isValid() && ref.getStore() == store) return position(store, ref);
        }
        return fakePlayer;
    }

    public static Vector3d position(Store<EntityStore> store, Ref<EntityStore> ref) {
        TransformComponent t = store.getComponent(ref, TransformComponent.getComponentType());
        return t == null ? null : new Vector3d(t.getPosition());
    }

    public static String stateOf(Store<EntityStore> store, Ref<EntityStore> ref) {
        StateSupport s = store.getComponent(ref, StateSupport.getComponentType());
        return s == null ? "?" : s.getStateName();
    }

    private void tick() {
        long started = Perf.start();
        tickMind();
        Perf.stop("WolfTick", started);
    }

    private void tickMind() {
        long now = System.nanoTime();
        double dt = lastTickNanos == 0 ? 0 : Math.min(2, (now - lastTickNanos) / 1e9);
        lastTickNanos = now;
        World w = Survival.world();
        Ref<EntityStore> ref = wolf();
        if (w == null || ref == null) return;
        Store<EntityStore> store = w.getEntityStore().getStore();
        long t = Perf.start();
        nav.keepTicking();
        logPreyDeaths(store);
        Perf.stop("WolfTick.nav", t);
        WolfMind mind = WolfMind.of(ref);
        Vector3d at = position(store, ref);
        String state = stateOf(store, ref);
        String top = state.contains(".") ? state.substring(0, state.indexOf('.')) : state;
        Vector3d player = player(store);
        t = Perf.start();
        feedSuspicion(mind, at, player, top, dt);
        Perf.stop("WolfTick.suspicion", t);
        t = Perf.start();
        tickDirector(dt, mind, at, player, top);
        Perf.stop("WolfTick.director", t);
        logLookBack(store, ref, mind, top);
        mind.top = top;
        if (!config.debug) return;
        t = Perf.start();
        logStateChange(store, ref, mind, at, state);
        logWhereabouts(store, ref, mind, at, state);
        Perf.stop("WolfTick.logs", t);
    }

    private void tickDirector(double dt, WolfMind mind, Vector3d at, Vector3d player, String top) {
        String busy = listed(config.backStageNeverDuring, top) ? "the wolf is in " + top : null;
        boolean backStageBroken = "BackStage".equals(mind.top) && listed(config.backStageBrokenBy, top);
        String broke = backStageBroken ? top : null;
        boolean seen = mind.meter("Main") >= SEEN_MAIN_METER;
        String line = director.tick(dt, config, player, at, seen, nav.grid(), busy, broke);
        if (line != null) log("%s", line);
    }

    private void logLookBack(Store<EntityStore> store, Ref<EntityStore> ref, WolfMind mind, String top) {
        NoiseMemory.Heard taken = NoiseMemory.lastTaken(ref);
        if (taken == null || taken.heardAtMillis() <= mind.lookBackNoiseMillis) return;
        if (top.equals("BackStage")) {
            log("backstage: looked back at %s %.2f (%s), %s", taken.kind(), taken.volume(),
                    placeName(taken.estimatedPosition()), facing(store, ref));
        }
        mind.lookBackNoiseMillis = taken.heardAtMillis();
    }

    private void logStateChange(Store<EntityStore> store, Ref<EntityStore> ref, WolfMind mind, Vector3d at,
                                String state) {
        if (state.equals(mind.state)) return;
        String from = mind.state.isEmpty() ? "spawn" : mind.state;
        String note = mind.note.isEmpty() ? "" : "; " + mind.note;
        String routeNote = mind.routeNote.isEmpty() ? "" : "; " + mind.routeNote;
        log("state %s -> %s (target %s, %s, meters%s%s%s)", from, state, target(store, ref, at), facing(store, ref),
                mind.meters(), note, routeNote);
        mind.state = state;
    }

    private void logWhereabouts(Store<EntityStore> store, Ref<EntityStore> ref, WolfMind mind, Vector3d at,
                                String state) {
        if (at == null) return;
        boolean moved = lastWhere == null || at.distance(lastWhere) > WHERE_LOG_DISTANCE;
        if (!moved || System.currentTimeMillis() - lastWhereMillis <= WHERE_LOG_MILLIS) return;
        log("at %.1f %.1f %.1f, %s%s, %s, target %s, route %s, meters%s, menace %.0f %s, "
                        + "steps %d (%d running), sniffs %d, calls %d",
                at.x, at.y, at.z, state, crouching(store, ref) ? " crouched" : "", facing(store, ref),
                target(store, ref, at), routeProgress(mind), mind.meters(), director.menace(), director.stage(),
                footsteps.steps, footsteps.runSteps, footsteps.sniffs, footsteps.calls);
        lastWhere = at;
        lastWhereMillis = System.currentTimeMillis();
    }

    private static String routeProgress(WolfMind mind) {
        int[] cells = mind.routeCells;
        if (cells == null) return "-";
        Vector3d wp = mind.waypoint;
        String toward = wp == null ? "" : String.format(" toward %.1f %.1f %.1f", wp.x, wp.y, wp.z);
        return mind.routeIndex + "/" + cells.length + toward;
    }

    private record Clue(Vector3d at, double weight, String why, double time) {}

    private final List<Clue> clues = new ArrayList<>();

    private void listenForClues() {
        SurvivalEvents.onNoise(e -> {
            if (e.source() == SurvivalEvents.NoiseSource.DOOR) {
                clues.add(new Clue(e.position(), config.suspicionDoor, "door moved", seconds()));
            }
            if (e.source() == SurvivalEvents.NoiseSource.THROW) {
                clues.add(new Clue(e.position(), config.suspicionThrow, "something thrown landed", seconds()));
            }
        });
        SurvivalEvents.onKeyPicked(e -> clues.add(new Clue(e.position(), config.suspicionKey, "key gone", seconds())));
        SurvivalEvents.onHide(e -> {
            if (!e.entered()) return;
            Vector3d spot = new Vector3d(e.spot().x, e.spot().y, e.spot().z);
            clues.add(new Clue(spot, config.suspicionHide, "hiding spot disturbed", seconds()));
        });
        SurvivalEvents.onTorch(e -> {
            World w = Survival.world();
            Ref<EntityStore> ref = wolf();
            PlayerRef p = Universe.get().getPlayer(e.player());
            if (!e.lit() || w == null || ref == null || p == null || p.getReference() == null) return;
            Store<EntityStore> store = w.getEntityStore().getStore();
            Vector3d at = position(store, p.getReference());
            Vector3d wolfAt = position(store, ref);
            if (at != null && wolfAt != null && at.distance(wolfAt) <= config.suspicionTorchRange)
                suspect(WolfMind.of(ref), at, config.suspicionTorch, "torch light glimpsed");
        });
    }

    private void feedSuspicion(WolfMind mind, Vector3d at, Vector3d player, String top, double dt) {
        for (NoiseMemory.Heard h : NoiseMemory.recent(mind.ref, RECENT_NOISES)) {
            if (h.heardAtMillis() <= mind.suspicionNoiseMillis) continue;
            String why = String.format("heard %s %.2f", h.kind(), h.volume());
            suspect(mind, h.estimatedPosition(), config.suspicionNoise * h.volume(), why);
            mind.suspicionNoiseMillis = h.heardAtMillis();
        }

        boolean chasing = isChase(top);
        double seen = mind.seenMeter();
        if (!chasing && player != null && seen >= config.suspicionSeenMeter) {
            suspect(mind, player, config.suspicionSeen * seen * dt, String.format("glimpsed, meter %.2f", seen));
        }
        boolean justCaught = System.currentTimeMillis() - mind.caughtMillis < JUST_CAUGHT_MILLIS;
        boolean lostTarget = !chasing && isChase(mind.top);
        if (lostTarget && !justCaught && at != null) suspect(mind, at, config.suspicionLost, "lost the target here");

        double now = seconds();
        clues.removeIf(c -> now - c.time() > config.suspicionClueSeconds);
        if (at == null) return;
        mind.suspicion.visit(at, config.suspicion());
        clues.removeIf(c -> {
            boolean near = c.at().distance(at) <= config.suspicionNoticeRange && Math.abs(c.at().y - at.y) <= 3;
            if (!near) return false;
            suspect(mind, c.at(), c.weight(), c.why() + " (noticed)");
            return true;
        });
    }

    void suspect(WolfMind mind, Vector3d at, double amount, String why) {
        if (amount <= 0) return;
        Suspicion.Place p = mind.suspicion.add(at, amount, why, seconds(), config.suspicion());
        if (amount < config.suspicionLogMin) return;
        double level = p.level(seconds(), config.suspicionHalfLife);
        log("suspicion +%.2f at %s: %s (now %.2f)", amount, placeName(p.at), why, level);
    }

    private static boolean isChase(String top) {
        return "Chase".equals(top) || "Kill".equals(top);
    }

    public String placeName(Vector3d at) {
        var grid = nav.grid();
        int cell = grid == null ? -1 : grid.nearest(at.x, at.y, at.z, 3);
        int room = cell < 0 || grid.rooms() == null ? -1 : grid.rooms().regionOf(cell);
        return room >= 0 ? "room " + room : String.format("%.0f %.0f %.0f", at.x, at.y, at.z);
    }

    public static double seconds() {
        return System.nanoTime() / 1e9;
    }

    private static boolean listed(String csv, String name) {
        for (String s : csv.split(",")) if (s.trim().equalsIgnoreCase(name)) return true;
        return false;
    }

    static String footsteps(Store<EntityStore> store, Ref<EntityStore> ref) {
        var mc = store.getComponent(ref, ModelComponent.getComponentType());
        if (mc == null) return "no model";
        StringBuilder b = new StringBuilder(mc.getModel().getModelAssetId());
        for (String set : new String[]{"Walk", "Run", "Sprint", "CrouchWalk"}) {
            var s = mc.getModel().getAnimationSetMap().get(set);
            boolean none = s == null || s.getAnimations().length == 0;
            int[] intervals = none ? null : s.getAnimations()[0].toPacket().footstepIntervals;
            boolean silent = intervals == null || intervals.length == 0;
            b.append(' ').append(set).append(' ').append(silent ? "silent" : Arrays.toString(intervals));
        }
        return b.toString();
    }

    static String facing(Store<EntityStore> store, Ref<EntityStore> ref) {
        var head = store.getComponent(ref, HeadRotation.getComponentType());
        TransformComponent body = store.getComponent(ref, TransformComponent.getComponentType());
        double headYaw = head == null ? Double.NaN : Math.toDegrees(head.getRotation().yaw());
        double bodyYaw = body == null ? Double.NaN : Math.toDegrees(body.getRotation().yaw());
        return String.format("head %.0f body %.0f", headYaw, bodyYaw);
    }

    static boolean crouching(Store<EntityStore> store, Ref<EntityStore> ref) {
        var m = store.getComponent(ref, MovementStatesComponent.getComponentType());
        return m != null && m.getMovementStates().crouching;
    }

    static String target(Store<EntityStore> store, Ref<EntityStore> wolf, Vector3d at) {
        var marked = store.getComponent(wolf, MarkedEntitySupport.getComponentType());
        if (marked == null) return "-";
        Ref<EntityStore> t = marked.getMarkedEntityRef(MarkedEntitySupport.DEFAULT_TARGET_SLOT);
        if (t == null || !t.isValid()) return "-";
        Vector3d p = position(store, t);
        PlayerRef player = store.getComponent(t, PlayerRef.getComponentType());
        var npc = store.getComponent(t, NPCComponent.getComponentType());
        String who = player != null ? player.getUsername() : npc != null ? npc.getRoleName() : "entity " + t.getIndex();
        return p == null || at == null ? who : String.format("%s %.1f blocks", who, p.distance(at));
    }

    public void log(String format, Object... args) {
        logger.at(Level.INFO).log("[NpcAiLab] werewolf: %s", String.format(format, args));
    }

    public void warn(String format, Object... args) {
        logger.at(Level.WARNING).log("[NpcAiLab] werewolf: %s", String.format(format, args));
    }
}
