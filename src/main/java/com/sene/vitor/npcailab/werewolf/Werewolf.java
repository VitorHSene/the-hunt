package com.sene.vitor.npcailab.werewolf;

import com.hypixel.hytale.component.NonSerialized;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.RemoveReason;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.math.vector.Rotation3f;
import com.hypixel.hytale.server.core.HytaleServer;
import com.hypixel.hytale.server.core.command.system.AbstractCommand;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.modules.entity.component.Invulnerable;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.npc.NPCPlugin;
import com.hypixel.hytale.server.npc.role.support.StateSupport;
import com.sene.vitor.npcailab.survival.Match;
import com.sene.vitor.npcailab.survival.Survival;
import com.sene.vitor.npcailab.werewolf.components.builders.BuilderActionWolfCatch;
import com.sene.vitor.npcailab.werewolf.components.builders.BuilderActionWolfMeter;
import com.sene.vitor.npcailab.werewolf.components.builders.BuilderSensorWolfMeter;
import com.sene.vitor.npcailab.werewolf.components.builders.BuilderActionWolfMarkSearched;
import com.sene.vitor.npcailab.werewolf.components.builders.BuilderSensorWolfDirector;
import com.sene.vitor.npcailab.werewolf.components.builders.BuilderSensorWolfHidden;
import com.sene.vitor.npcailab.werewolf.components.builders.BuilderSensorWolfReach;
import com.sene.vitor.npcailab.werewolf.components.builders.BuilderSensorWolfRoute;
import com.sene.vitor.npcailab.werewolf.components.builders.BuilderSensorWolfSearchTarget;
import com.sene.vitor.npcailab.werewolf.components.builders.BuilderSensorWolfSight;
import com.sene.vitor.npcailab.werewolf.director.Director;
import com.sene.vitor.npcailab.werewolf.director.DirectorHooks;
import org.joml.Vector3d;

import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;

public final class Werewolf {

    private static volatile Werewolf instance;

    public static Werewolf get() {
        return instance;
    }

    private final HytaleLogger logger;
    private final Path configFile;
    private volatile WerewolfConfig config;
    private final WolfNav nav;
    private Director director = new Director(DirectorHooks.NONE);
    private Ref<EntityStore> wolf;
    private Vector3d fakePlayer;
    private long lastTickNanos, lastWhereMillis;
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
        npc.registerCoreComponentType(com.sene.vitor.npcailab.werewolf.components.builders.BuilderActionWolfKill.TYPE, com.sene.vitor.npcailab.werewolf.components.builders.BuilderActionWolfKill::new);
        npc.registerCoreComponentType(com.sene.vitor.npcailab.werewolf.components.builders.BuilderEntityFilterWolfHidden.TYPE, com.sene.vitor.npcailab.werewolf.components.builders.BuilderEntityFilterWolfHidden::new);
        npc.registerCoreComponentType(BuilderSensorWolfMeter.TYPE, BuilderSensorWolfMeter::new);
        Survival.registerHunter("werewolf", () -> new WerewolfHunter(this));
        plugin.getEntityStoreRegistry().registerSystem(new WolfRemovalLog(this));
        HytaleServer.get().getTaskScheduler().scheduleAtFixedRate(() -> {
            World w = Survival.world();
            if (w != null) w.execute(this::tick);
        }, 1000, (long) (config.directorEverySeconds * 1000), TimeUnit.MILLISECONDS);
        HytaleServer.get().getTaskScheduler().scheduleAtFixedRate(() -> {
            World w = Survival.world();
            Ref<EntityStore> ref = wolf();
            if (w != null && ref != null) w.execute(() -> {
                if (ref.isValid()) footsteps.tick(config, w.getEntityStore().getStore(), ref, config.stepsEverySeconds, stateOf(w.getEntityStore().getStore(), ref));
            });
        }, 1000, (long) (config.stepsEverySeconds * 1000), TimeUnit.MILLISECONDS);
        HytaleServer.get().getTaskScheduler().scheduleAtFixedRate(() -> {
            World w = Survival.world();
            Ref<EntityStore> ref = wolf();
            if (w != null && ref != null) w.execute(() -> {
                if (ref.isValid()) debugDraw.draw(this, w.getEntityStore().getStore(), ref, WolfMind.of(ref));
            });
        }, 1000, (long) (config.debugEverySeconds * 1000), TimeUnit.MILLISECONDS);
    }

    public WerewolfConfig config() { return config; }
    public WolfNav nav() { return nav; }
    final WolfDebugDraw debugDraw = new WolfDebugDraw();
    private final WolfFootsteps footsteps = new WolfFootsteps();
    public Director director() { return director; }
    Ref<EntityStore> wolf() { return wolf != null && wolf.isValid() ? wolf : null; }
    boolean isWolf(Ref<EntityStore> ref) { return ref.equals(wolf); }

    public String reload() {
        config = WerewolfConfig.load(configFile);
        return "Reloaded " + configFile.getFileName() + "; /sv nav rebuild applies a new body.";
    }

    public AbstractCommand[] commands() {
        return new AbstractCommand[]{new NavCommand(this), new WolfCommand(this)};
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
        lastWhere = null;
        log("spawned %s at %.1f %.1f %.1f", role, at.x, at.y, at.z);
        log("footsteps: %s", footsteps(store, wolf));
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
        PlayerRef p = player == null || !player.isValid() ? null : store.getComponent(player, PlayerRef.getComponentType());
        if (p == null) return;
        UUID uuid = p.getUuid();
        WolfJumpscare.play(this, store, wolf, player, () -> Survival.caught(uuid));
    }

    private final java.util.List<Ref<EntityStore>> prey = new java.util.ArrayList<>();

    void spawnPrey(Store<EntityStore> store, Vector3d at, String role) {
        var spawned = NPCPlugin.get().spawnNPC(store, role, null, at, new Rotation3f(0f, 0f, 0f));
        if (spawned == null) {
            warn("could not spawn role %s", role);
            return;
        }
        prey.add(spawned.first());
        store.putComponent(spawned.first(), EntityStore.REGISTRY.getNonSerializedComponentType(), NonSerialized.get());
        if (role.equals(com.sene.vitor.npcailab.werewolf.components.EntityFilterWolfHidden.TEST_ROLE))
            store.putComponent(spawned.first(), Invulnerable.getComponentType(), Invulnerable.INSTANCE);
        log("prey %s spawned at %.1f %.1f %.1f", role, at.x, at.y, at.z);
    }

    private void logPreyDeaths(Store<EntityStore> store) {
        prey.removeIf(r -> {
            boolean dead = !r.isValid() || store.getArchetype(r).contains(com.hypixel.hytale.server.core.modules.entity.damage.DeathComponent.getComponentType());
            if (dead) log("prey caught: %s", r.isValid() ? "dead at " + position(store, r) : "removed");
            return dead;
        });
    }

    void despawnPrey(Store<EntityStore> store) {
        for (Ref<EntityStore> r : prey) if (r.isValid()) store.removeEntity(r, RemoveReason.REMOVE);
        prey.clear();
        java.util.List<Ref<EntityStore>> near = new java.util.ArrayList<>();
        store.getResource(com.hypixel.hytale.server.core.modules.entity.EntityModule.get().getEntitySpatialResourceType())
                .getSpatialStructure().collect(new Vector3d(1080, 60, 330), 200, near);
        for (Ref<EntityStore> r : near) {
            var npc = r.isValid() ? store.getComponent(r, com.hypixel.hytale.server.npc.components.NPCComponent.getComponentType()) : null;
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

    static Vector3d position(Store<EntityStore> store, Ref<EntityStore> ref) {
        TransformComponent t = store.getComponent(ref, TransformComponent.getComponentType());
        return t == null ? null : new Vector3d(t.getPosition());
    }

    static String stateOf(Store<EntityStore> store, Ref<EntityStore> ref) {
        StateSupport s = store.getComponent(ref, StateSupport.getComponentType());
        return s == null ? "?" : s.getStateName();
    }

    private void tick() {
        long now = System.nanoTime();
        double dt = lastTickNanos == 0 ? 0 : Math.min(2, (now - lastTickNanos) / 1e9);
        lastTickNanos = now;
        World w = Survival.world();
        Ref<EntityStore> ref = wolf();
        if (w == null || ref == null) return;
        Store<EntityStore> store = w.getEntityStore().getStore();
        nav.keepTicking();
        logPreyDeaths(store);
        WolfMind mind = WolfMind.of(ref);
        Vector3d at = position(store, ref);
        String line = director.tick(dt, config, player(store), at, mind.meter("Main") >= 0.5, nav.grid());
        if (line != null) log("%s", line);
        if (!config.debug) return;
        String state = stateOf(store, ref);
        if (!state.equals(mind.state)) {
            log("state %s -> %s (target %s, meters%s%s%s)", mind.state.isEmpty() ? "spawn" : mind.state, state, target(store, ref, at), mind.meters(),
                    mind.note.isEmpty() ? "" : "; " + mind.note, mind.routeNote.isEmpty() ? "" : "; " + mind.routeNote);
            mind.state = state;
        }
        if (at != null && (lastWhere == null || at.distance(lastWhere) > 1.5) && System.currentTimeMillis() - lastWhereMillis > 2000) {
            int[] cells = mind.routeCells;
            Vector3d wp = mind.waypoint;
            log("at %.1f %.1f %.1f, %s%s, target %s, route %s, meters%s, menace %.0f %s, steps %d (%d running), sniffs %d", at.x, at.y, at.z, state, crouching(store, ref) ? " crouched" : "", target(store, ref, at),
                    cells == null ? "-" : mind.routeIndex + "/" + cells.length + (wp == null ? "" : String.format(" toward %.1f %.1f %.1f", wp.x, wp.y, wp.z)),
                    mind.meters(),
                    director.menace(), director.stage(), footsteps.steps, footsteps.runSteps, footsteps.sniffs);
            lastWhere = at;
            lastWhereMillis = System.currentTimeMillis();
        }
    }

    static String footsteps(Store<EntityStore> store, Ref<EntityStore> ref) {
        var mc = store.getComponent(ref, com.hypixel.hytale.server.core.modules.entity.component.ModelComponent.getComponentType());
        if (mc == null) return "no model";
        StringBuilder b = new StringBuilder(mc.getModel().getModelAssetId());
        for (String set : new String[]{"Walk", "Run", "Sprint", "CrouchWalk"}) {
            var s = mc.getModel().getAnimationSetMap().get(set);
            int[] f = s == null || s.getAnimations().length == 0 ? null : s.getAnimations()[0].toPacket().footstepIntervals;
            b.append(' ').append(set).append(' ').append(f == null || f.length == 0 ? "silent" : java.util.Arrays.toString(f));
        }
        return b.toString();
    }

    static boolean crouching(Store<EntityStore> store, Ref<EntityStore> ref) {
        var m = store.getComponent(ref, com.hypixel.hytale.server.core.entity.movement.MovementStatesComponent.getComponentType());
        return m != null && m.getMovementStates().crouching;
    }

    static String target(Store<EntityStore> store, Ref<EntityStore> wolf, Vector3d at) {
        var marked = store.getComponent(wolf, com.hypixel.hytale.server.npc.role.support.MarkedEntitySupport.getComponentType());
        Ref<EntityStore> t = marked == null ? null : marked.getMarkedEntityRef(com.hypixel.hytale.server.npc.role.support.MarkedEntitySupport.DEFAULT_TARGET_SLOT);
        if (t == null || !t.isValid()) return "-";
        Vector3d p = position(store, t);
        PlayerRef player = store.getComponent(t, PlayerRef.getComponentType());
        var npc = store.getComponent(t, com.hypixel.hytale.server.npc.components.NPCComponent.getComponentType());
        String who = player != null ? player.getUsername() : npc != null ? npc.getRoleName() : "entity " + t.getIndex();
        return p == null || at == null ? who : String.format("%s %.1f blocks", who, p.distance(at));
    }

    public void log(String format, Object... args) {
        logger.at(Level.INFO).log("[NpcAiLab] werewolf: %s", String.format(format, args));
    }

    void warn(String format, Object... args) {
        logger.at(Level.WARNING).log("[NpcAiLab] werewolf: %s", String.format(format, args));
    }
}
