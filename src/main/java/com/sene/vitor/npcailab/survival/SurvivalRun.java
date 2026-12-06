package com.sene.vitor.npcailab.survival;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.RemoveReason;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.math.iterator.BlockIterator;
import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.math.vector.Rotation3f;
import com.hypixel.hytale.protocol.AnimationSlot;
import com.hypixel.hytale.protocol.BlockMaterial;
import com.hypixel.hytale.protocol.Color;
import com.hypixel.hytale.protocol.MovementStates;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.entity.movement.MovementStatesComponent;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.modules.entity.EntityModule;
import com.hypixel.hytale.server.core.modules.entity.component.HeadRotation;
import com.hypixel.hytale.server.core.modules.entity.component.Invulnerable;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.teleport.Teleport;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.ParticleUtil;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.core.util.EventTitleUtil;
import com.hypixel.hytale.server.core.util.NotificationUtil;
import com.hypixel.hytale.protocol.packets.interface_.EventTitleStyle;
import com.hypixel.hytale.protocol.packets.interface_.NotificationStyle;
import com.hypixel.hytale.server.npc.NPCPlugin;
import com.hypixel.hytale.server.npc.entities.NPCEntity;
import com.hypixel.hytale.server.npc.util.NPCPhysicsMath;
import com.sene.vitor.npcailab.config.SensesConfig;
import com.sene.vitor.npcailab.hearing.Hearing;
import com.sene.vitor.npcailab.hearing.Noise;
import com.sene.vitor.npcailab.hearing.NoiseMemory;
import com.sene.vitor.npcailab.novelty.NoveltyMemory;
import com.sene.vitor.npcailab.scent.ScentTrails;
import com.sene.vitor.npcailab.survival.Directive.Mode;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

public final class SurvivalRun {

    private final Survival survival;
    private final World world;
    private final Ref<EntityStore> player;
    private final PlayerRef playerRef;
    private final MapLayout layout;
    private final Learning learning;
    private final Director director = new Director();
    private final WerewolfBrain brain;
    private final Random random = new Random();
    private final long startNanos = System.nanoTime();

    private Ref<EntityStore> wolf;
    private final List<MapLayout.Spot> keys = new ArrayList<>();
    private int keysFound, keysNeeded;
    private MapLayout.Spot hint;

    private final Map<MapLayout.Spot, Double> litUntil = new HashMap<>();
    private final Map<MapLayout.Spot, Double> torchHeld = new HashMap<>();
    private final Map<MapLayout.Spot, Double> cooldownUntil = new HashMap<>();
    private final Set<MapLayout.Spot> insideDoor = new HashSet<>();
    private final Set<Long> fireKeys = new HashSet<>();
    private MapLayout.Spot hiddenIn;

    private double lastNow, scentWalked, nextMarker, nextStatus, exitMessageAt = -10;
    private Vector3d lastPlayerPos;
    private Mode lastMode;
    private boolean over;

    SurvivalRun(Survival survival, World world, Ref<EntityStore> player, PlayerRef playerRef, MapLayout layout, Learning learning) {
        this.survival = survival;
        this.world = world;
        this.player = player;
        this.playerRef = playerRef;
        this.layout = layout;
        this.learning = learning;
        this.brain = new WerewolfBrain(learning);
    }

    private SurvivalConfig c() {
        return survival.config();
    }

    public boolean isOver() { return over; }
    public Ref<EntityStore> wolf() { return wolf; }
    public Director director() { return director; }
    public WerewolfBrain brain() { return brain; }
    public int keysFound() { return keysFound; }
    public int keysNeeded() { return keysNeeded; }

    private double now() {
        return (System.nanoTime() - startNanos) / 1e9;
    }

    void start(Store<EntityStore> store) {
        chooseKeys();
        MapLayout.Spot start = layout.first("start");
        if (start != null) {
            store.putComponent(player, Teleport.getComponentType(),
                    Teleport.createForPlayer(world, new Vector3d(start.x, start.y, start.z), new Rotation3f(0f, 0f, 0f)));
        }
        spawnWolf(store);
        survival.log("run: started in %s, %d keys needed at %s; learned so far: %s", world.getName(), keysNeeded,
                keys.stream().map(MapLayout.Spot::describe).toList(), learning.describe());
        title("Find the " + keysNeeded + " seals", "Then reach the door. Something hunts by sound and smell.");
    }

    private void chooseKeys() {
        List<MapLayout.Spot> candidates = new ArrayList<>(layout.spots("key"));
        Collections.shuffle(candidates, random);
        keysNeeded = Math.min(c().keysNeeded, candidates.size());
        if (keysNeeded < c().keysNeeded) {
            survival.log("run: only %d key spots on this map, needing %d instead of %d", candidates.size(), keysNeeded, c().keysNeeded);
        }
        Set<String> regionsUsed = new HashSet<>();
        for (MapLayout.Spot s : candidates) {
            if (keys.size() >= keysNeeded) break;
            if (regionsUsed.add(regionName(s.x, s.y, s.z))) keys.add(s);
        }
        for (MapLayout.Spot s : candidates) {
            if (keys.size() >= keysNeeded) break;
            if (!keys.contains(s)) keys.add(s);
        }
    }

    private void spawnWolf(Store<EntityStore> store) {
        MapLayout.Spot den = layout.first("den");
        Vector3d at;
        if (den != null) {
            at = new Vector3d(den.x, den.y, den.z);
        } else {
            Vector3d p = position(store, player);
            at = new Vector3d(p.x + 12, p.y, p.z);
        }
        var spawned = NPCPlugin.get().spawnNPC(store, c().werewolfRole, null, at, new Rotation3f(0f, 0f, 0f));
        if (spawned == null) {
            survival.log("run: could not spawn %s, is the role loaded?", c().werewolfRole);
            message("Could not spawn " + c().werewolfRole + ", see the server log.");
            return;
        }
        wolf = spawned.first();
        store.putComponent(wolf, Invulnerable.getComponentType(), Invulnerable.INSTANCE);
        NoiseMemory.listen(wolf);
        survival.log("werewolf: spawned at %.0f %.0f %.0f%s", at.x, at.y, at.z, den == null ? " (no den spot, 12 blocks east of the player)" : " (den)");
    }

    void tick() {
        if (over) return;
        Store<EntityStore> store = world.getEntityStore().getStore();
        if (!player.isValid()) {
            stop(store, "the player left");
            return;
        }
        if (wolf == null || !wolf.isValid()) {
            survival.log("werewolf: gone (unloaded or removed), respawning at the den");
            spawnWolf(store);
            if (wolf == null) return;
        }
        double now = now();
        double dt = Math.min(1, now - lastNow);
        lastNow = now;
        SurvivalConfig c = c();

        Vector3d pp = position(store, player);
        Vector3d wp = position(store, wolf);
        if (pp == null || wp == null) return;
        MovementStatesComponent movement = store.getComponent(player, MovementStatesComponent.getComponentType());
        MovementStates ms = movement == null ? new MovementStates() : movement.getMovementStates();
        boolean crouching = ms.crouching || ms.forcedCrouching;
        Player playerComponent = store.getComponent(player, Player.getComponentType());
        ItemStack held = playerComponent == null || playerComponent.getInventory() == null ? null : playerComponent.getInventory().getItemInHand();
        boolean torch = held != null && SensesConfig.matchesAny(held.getItemId(), c.torchItems);
        MapLayout.Region playerRegion = layout.regionAt(pp.x, pp.y, pp.z);
        MapLayout.Region wolfRegion = layout.regionAt(wp.x, wp.y, wp.z);

        layScent(pp, playerRegion);
        pickUpKeys(store, pp);
        if (over) return;
        if (tryExit(store, pp)) return;
        walkThroughDoors(pp, crouching);
        tendBraziers(pp, torch, now);
        boolean hidden = updateHiding(pp, crouching);

        boolean behind = !NPCPhysicsMath.inViewSector(pp.x, pp.z, yaw(store, player), (float) Math.toRadians(120), wp.x, wp.z);
        boolean sees = !hidden && sees(store, wp, pp, playerRegion, wolfRegion, crouching, torch);
        NoiseMemory.listen(wolf);
        NoiseMemory.Heard heard = NoiseMemory.take(wolf, c.investigateMinVolume, 3);
        Vector3d scent = smell(wp, wolfRegion, c);

        double distance = wp.distance(pp);
        for (String event : director.update(dt, distance, sees, c)) survival.log("director: %s", event);
        if (director.hintDue(c)) {
            List<MapLayout.Spot> spots = layout.spots.stream().filter(s -> !s.type.equals("exit")).toList();
            hint = Director.pickHint(director.phase(), pp.x, pp.y, pp.z, spots, layout.first("den"), c.hintFuzz, random);
            director.hinted();
            if (hint != null) {
                survival.log("director: %s hint -> %s (player in %s, tension %.2f)", director.phase().name().toLowerCase(),
                        hint.describe(), playerRegion == null ? "no region" : playerRegion.name, director.tension());
            }
        }

        WerewolfBrain.Perception perception = new WerewolfBrain.Perception(
                now, wp, pp, sees, ms.sprinting,
                hidden, hiddenIn, hidden ? scentAgeNear(hiddenIn) : Double.MAX_VALUE,
                torch, behind, litBraziers(now),
                heard == null ? null : heard.kind(), heard == null ? null : heard.estimatedPosition(), heard == null ? 0 : heard.volume(),
                scent,
                hint, nearestSpot(pp), layout.spots("hide"),
                director.phase() == Director.Phase.BREATHER);
        WerewolfBrain.Thought thought = brain.think(perception, c);
        for (String line : thought.log()) survival.log("werewolf: %s", line);
        if (thought.tactic() != null) learn(thought.tactic());

        Directive.set(wolf, new Directive(thought.mode(), thought.target(), thought.mode() == Mode.Chase ? player : null));
        if (thought.mode() != lastMode) {
            survival.log("werewolf: %s -> %s at %s", lastMode, thought.mode(), fmt(thought.target()));
            playStatusAnimation(store, thought.mode());
            lastMode = thought.mode();
        }
        syncFires(now, torch && !(learning.knows("flankTorch") && behind) ? pp : null);
        markers(store, now);
        if (survival.debugOverlay(world.getName())) debugOverlay(store, now, wp, pp, playerRegion, hidden, sees);

        if (thought.caught()) caught(store);
    }

    private void playStatusAnimation(Store<EntityStore> store, Mode mode) {
        NPCEntity npc = store.getComponent(wolf, NPCEntity.getComponentType());
        if (npc == null) return;
        String animation = switch (mode) {
            case Search -> c().searchAnimation;
            case Fear -> c().fearAnimation;
            default -> null;
        };
        npc.playAnimation(wolf, AnimationSlot.Status, animation == null || animation.isBlank() ? null : animation, store);
    }


    private boolean sees(Store<EntityStore> store, Vector3d wp, Vector3d pp, MapLayout.Region playerRegion,
                         MapLayout.Region wolfRegion, boolean crouching, boolean torch) {
        SurvivalConfig c = c();
        double distance = wp.distance(pp);
        double range = WerewolfBrain.sightRange(c, playerRegion, wolfRegion, crouching, torch);
        if (distance > Math.max(range, c.nearSenseRange)) return false;
        if (distance > c.nearSenseRange
                && !NPCPhysicsMath.inViewSector(wp.x, wp.z, yaw(store, wolf), (float) Math.toRadians(c.viewSectorDegrees), pp.x, pp.z)) {
            return false;
        }
        return lineOfSight(new Vector3d(wp.x, wp.y + c.eyeHeight, wp.z), new Vector3d(pp.x, pp.y + 1.5, pp.z));
    }

    private boolean lineOfSight(Vector3d from, Vector3d to) {
        boolean[] clear = {true};
        String cover = c().sightCoverBlocks;
        BlockIterator.iterateFromTo(from.x, from.y, from.z, to.x, to.y, to.z, (x, y, z, a, b, d, e, f, g) -> {
            BlockType type = blockAt(x, y, z);
            if (type == null) return true;
            boolean blocks = type.getMaterial() == BlockMaterial.Solid;
            if (!blocks && SensesConfig.matchesAny(type.getId(), cover)) {
                MapLayout.Region r = layout.regionAt(x + 0.5, y + 0.5, z + 0.5);
                blocks = r != null && r.outdoor;
            }
            if (blocks) clear[0] = false;
            return clear[0];
        });
        return clear[0];
    }

    private BlockType blockAt(int x, int y, int z) {
        ChunkStore chunks = world.getChunkStore();
        Ref<ChunkStore> section = chunks.getChunkSectionReference(
                ChunkUtil.chunkCoordinate(x), ChunkUtil.chunkCoordinate(y), ChunkUtil.chunkCoordinate(z));
        if (section == null || !section.isValid()) return null;
        BlockSection blocks = section.getStore().getComponent(section, BlockSection.getComponentType());
        if (blocks == null) return null;
        int id = blocks.get(x, y, z);
        return id == 0 ? null : BlockType.getAssetMap().getAsset(id);
    }

    private Vector3d smell(Vector3d wp, MapLayout.Region wolfRegion, SurvivalConfig c) {
        double range = c.smellRange * (wolfRegion != null && wolfRegion.outdoor ? c.outdoorSmell : 1);
        long after = ScentTrails.followedUpTo(wolf);
        ScentTrails.ScentPoint freshest = null;
        for (ScentTrails.ScentPoint p : ScentTrails.fresh(world.getName(), c.scentLifetimeSeconds)) {
            if (p.laidAtMillis() <= after || wp.distance(p.position()) > range) continue;
            if (freshest == null || p.laidAtMillis() > freshest.laidAtMillis()) freshest = p;
        }
        if (freshest == null) return null;
        if (wp.distance(freshest.position()) < c.arriveDistance) {
            ScentTrails.reached(wolf, freshest.laidAtMillis());
            return null;
        }
        return new Vector3d(freshest.position());
    }

    private double scentAgeNear(MapLayout.Spot spot) {
        long now = System.currentTimeMillis();
        double best = Double.MAX_VALUE;
        for (ScentTrails.ScentPoint p : ScentTrails.fresh(world.getName(), c().scentLifetimeSeconds)) {
            if (spot.distanceTo(p.position().x, p.position().y, p.position().z) <= c().sniffDistance) best = Math.min(best, p.ageSeconds(now));
        }
        return best;
    }

    private void layScent(Vector3d pp, MapLayout.Region region) {
        if (lastPlayerPos != null) scentWalked += Math.hypot(pp.x - lastPlayerPos.x, pp.z - lastPlayerPos.z);
        lastPlayerPos = new Vector3d(pp);
        if (c().scentEveryBlocks <= 0 || scentWalked < c().scentEveryBlocks) return;
        scentWalked = 0;
        ScentTrails.lay(world.getName(), new Vector3d(pp), region == null ? 1 : region.scent);
    }


    private double radius(MapLayout.Spot s, double fallback) {
        return s.radius > 0 ? s.radius : fallback;
    }

    private void pickUpKeys(Store<EntityStore> store, Vector3d pp) {
        for (MapLayout.Spot key : List.copyOf(keys)) {
            if (key.distanceTo(pp.x, pp.y, pp.z) > radius(key, c().keyPickupRadius)) continue;
            keys.remove(key);
            keysFound++;
            survival.log("run: seal %d/%d found at %s", keysFound, keysNeeded, key.describe());
            title("Seal " + keysFound + " of " + keysNeeded, keysFound >= keysNeeded ? "Now find the door." : null);
            emitNoise("Key", new Vector3d(key.x, key.y, key.z), c().doorNoiseDistance * 0.5);
        }
    }

    private boolean tryExit(Store<EntityStore> store, Vector3d pp) {
        for (MapLayout.Spot exit : layout.spots("exit")) {
            if (exit.distanceTo(pp.x, pp.y, pp.z) > radius(exit, c().exitRadius)) continue;
            if (keysFound >= keysNeeded) {
                survival.log("run: escaped with %d/%d seals after %.0fs; %s", keysFound, keysNeeded, now(), learning.describe());
                title("Escaped", String.format("%.0f seconds. It will remember how you played.", now()));
                stop(store, "escaped");
                return true;
            }
            if (now() - exitMessageAt > 3) {
                exitMessageAt = now();
                message(String.format("The door is sealed (%d/%d).", keysFound, keysNeeded));
            }
        }
        return false;
    }

    private void walkThroughDoors(Vector3d pp, boolean crouching) {
        for (MapLayout.Spot door : layout.spots("door")) {
            boolean inside = door.distanceTo(pp.x, pp.y, pp.z) <= radius(door, c().doorRadius);
            if (inside && insideDoor.add(door)) useDoor(door, crouching);
            if (!inside) insideDoor.remove(door);
        }
    }

    private void useDoor(MapLayout.Spot door, boolean crouching) {
        if (!offCooldown(door, c().doorCooldownSeconds)) return;
        double range = c().doorNoiseDistance * (crouching ? c().doorCrouchFactor : 1);
        survival.log("noise: door creaks at %s (%.0f blocks%s)", door.describe(), range, crouching ? ", sneaking" : "");
        emitNoise("Door", new Vector3d(door.x, door.y, door.z), range);
    }

    private void useLure(MapLayout.Spot lure) {
        if (!offCooldown(lure, c().lureCooldownSeconds)) return;
        survival.log("noise: lure %s triggered", lure.describe());
        emitNoise("Lure", new Vector3d(lure.x, lure.y + 0.5, lure.z), c().lureNoiseDistance);
        learn("lure");
    }

    private void light(MapLayout.Spot brazier, String how) {
        boolean wasLit = litUntil.containsKey(brazier);
        litUntil.put(brazier, now() + c().brazierBurnSeconds);
        survival.log("fire: brazier %s %s (%s), burns %.0fs", brazier.describe(), wasLit ? "rekindled" : "lit", how, c().brazierBurnSeconds);
    }

    private void tendBraziers(Vector3d pp, boolean torch, double now) {
        litUntil.entrySet().removeIf(e -> {
            if (e.getValue() > now) return false;
            survival.log("fire: brazier %s burned out", e.getKey().describe());
            return true;
        });
        for (MapLayout.Spot brazier : layout.spots("brazier")) {
            boolean near = torch && brazier.distanceTo(pp.x, pp.y, pp.z) <= radius(brazier, c().brazierRadius);
            if (!near || litUntil.containsKey(brazier)) {
                torchHeld.remove(brazier);
                continue;
            }
            double since = torchHeld.computeIfAbsent(brazier, b -> now);
            if (now - since >= c().lightHoldSeconds) {
                torchHeld.remove(brazier);
                light(brazier, "torch");
            }
        }
    }

    private List<Vector3d> litBraziers(double now) {
        List<Vector3d> out = new ArrayList<>();
        litUntil.forEach((b, until) -> { if (until > now) out.add(new Vector3d(b.x, b.y, b.z)); });
        return out;
    }

    private boolean updateHiding(Vector3d pp, boolean crouching) {
        MapLayout.Spot in = null;
        if (crouching || !c().hideNeedsCrouch) {
            for (MapLayout.Spot hide : layout.spots("hide")) {
                if (hide.distanceTo(pp.x, pp.y, pp.z) <= radius(hide, c().hideRadius)) {
                    in = hide;
                    break;
                }
            }
        }
        if (in != null && in != hiddenIn) {
            survival.log("hiding: player hides in the %s at %s", WerewolfBrain.kindOf(in), in.describe());
            learn("hide:" + WerewolfBrain.kindOf(in));
        } else if (in == null && hiddenIn != null) {
            survival.log("hiding: player left the %s", WerewolfBrain.kindOf(hiddenIn));
        }
        hiddenIn = in;
        return in != null;
    }

    private boolean offCooldown(MapLayout.Spot spot, double seconds) {
        double now = now();
        if (cooldownUntil.getOrDefault(spot, -1.0) > now) return false;
        cooldownUntil.put(spot, now + seconds);
        return true;
    }

    void onBlock(Vector3d at, boolean broken) {
        if (over) return;
        for (MapLayout.Spot s : layout.spots) {
            double d = s.distanceTo(at.x, at.y, at.z);
            switch (s.type) {
                case "door" -> { if (!broken && d <= radius(s, c().doorRadius) + 1) useDoor(s, false); }
                case "lure" -> { if (d <= radius(s, c().lureRadius)) useLure(s); }
                case "brazier" -> { if (!broken && d <= radius(s, c().brazierRadius)) light(s, "used"); }
                default -> {}
            }
        }
    }

    private void learn(String tactic) {
        String unlock = learning.record(tactic, c());
        survival.log("learning: %s used %d time(s)", tactic, learning.count(tactic));
        if (unlock != null) survival.log("learning: UNLOCKED %s after %d uses of %s", unlock, learning.count(tactic), tactic);
    }

    private void emitNoise(String kind, Vector3d at, double maxDistance) {
        Hearing hearing = survival.hearing();
        hearing.emit(world, new Noise(kind, at, Math.min(4, maxDistance), maxDistance, player));
    }

    private void syncFires(double now, Vector3d torchAt) {
        Set<Long> current = new HashSet<>();
        for (Vector3d b : litBraziers(now)) current.add(addFire(b, "Brazier"));
        if (torchAt != null) current.add(addFire(torchAt, "Torch"));
        for (Long key : fireKeys) if (!current.contains(key)) NoveltyMemory.remove(world.getName(), key);
        fireKeys.clear();
        fireKeys.addAll(current);
    }

    private long addFire(Vector3d at, String what) {
        int x = (int) Math.floor(at.x), y = (int) Math.floor(at.y), z = (int) Math.floor(at.z);
        long key = NoveltyMemory.key(x, y, z);
        if (!fireKeys.contains(key)) NoveltyMemory.add(world.getName(), x, y, z, what, true);
        return key;
    }


    private void caught(Store<EntityStore> store) {
        survival.log("run: CAUGHT after %.0fs with %d/%d seals; %s", now(), keysFound, keysNeeded, learning.describe());
        title("Caught", "/sv start to try again. It remembers how you hid.");
        MapLayout.Spot start = layout.first("start");
        if (start != null) {
            store.putComponent(player, Teleport.getComponentType(),
                    Teleport.createForPlayer(world, new Vector3d(start.x, start.y, start.z), new Rotation3f(0f, 0f, 0f)));
        }
        stop(store, "caught");
    }

    void stop(Store<EntityStore> store, String why) {
        if (over) return;
        over = true;
        for (Long key : fireKeys) NoveltyMemory.remove(world.getName(), key);
        fireKeys.clear();
        if (wolf != null) {
            Directive.clear(wolf);
            if (wolf.isValid()) store.removeEntity(wolf, RemoveReason.REMOVE);
        }
        ScentTrails.clear(world.getName());
        survival.log("run: stopped in %s (%s)", world.getName(), why);
    }


    private void markers(Store<EntityStore> store, double now) {
        if (now < nextMarker) return;
        nextMarker = now + c().markerEverySeconds;
        for (MapLayout.Spot key : keys) particle(store, c().keyParticle, new Vector3d(key.x, key.y + 0.8, key.z), null);
        for (Vector3d b : litBraziers(now)) particle(store, c().fireParticle, new Vector3d(b.x, b.y + 1, b.z), null);
    }

    private void debugOverlay(Store<EntityStore> store, double now, Vector3d wp, Vector3d pp, MapLayout.Region playerRegion,
                              boolean hidden, boolean sees) {
        if (now < nextStatus) return;
        nextStatus = now + 1;
        Color modeColor = switch (brain.mode()) {
            case Chase, Pursue -> new Color((byte) 255, (byte) 0, (byte) 0);
            case Stalk -> new Color((byte) 255, (byte) 128, (byte) 0);
            case Fear, Circle -> new Color((byte) 255, (byte) 255, (byte) 0);
            case Search, CheckHide -> new Color((byte) 160, (byte) 0, (byte) 255);
            default -> new Color((byte) 0, (byte) 255, (byte) 0);
        };
        particle(store, c().debugParticle, new Vector3d(wp.x, wp.y + 3, wp.z), modeColor);
        if (brain.target() != null) particle(store, c().debugParticle, new Vector3d(brain.target()).add(0, 0.5, 0), modeColor);
        Color regionColor = new Color((byte) 0, (byte) 160, (byte) 255);
        for (MapLayout.Region r : layout.regions) {
            double cx = (r.minX + r.maxX + 1) / 2.0, cz = (r.minZ + r.maxZ + 1) / 2.0;
            if (Math.hypot(cx - pp.x, cz - pp.z) > 48) continue;
            for (Vector3d edge : edgePoints(r)) particle(store, c().debugParticle, edge, regionColor);
        }
        String status = String.format("tension %.2f %s | werewolf %s | seals %d/%d | %s%s%s",
                director.tension(), director.phase(), brain.mode(), keysFound, keysNeeded,
                playerRegion == null ? "no region" : playerRegion.name, hidden ? " | hidden" : "", sees ? " | SEEN" : "");
        NotificationUtil.sendNotification(playerRef.getPacketHandler(), Message.raw(status), null, null, null,
                NotificationStyle.Default, "npcailab-survival");
        survival.log("status: %s | werewolf at %s target %s | distance %.1f", status, fmt(wp), fmt(brain.target()), wp.distance(pp));
    }

    private static List<Vector3d> edgePoints(MapLayout.Region r) {
        List<Vector3d> out = new ArrayList<>();
        double y = r.minY + 0.2;
        double x0 = r.minX, x1 = r.maxX + 1, z0 = r.minZ, z1 = r.maxZ + 1;
        double step = Math.max(2, (x1 - x0 + z1 - z0) / 40);
        for (double x = x0; x <= x1; x += step) { out.add(new Vector3d(x, y, z0)); out.add(new Vector3d(x, y, z1)); }
        for (double z = z0; z <= z1; z += step) { out.add(new Vector3d(x0, y, z)); out.add(new Vector3d(x1, y, z)); }
        return out;
    }

    private void particle(Store<EntityStore> store, String system, Vector3d at, Color color) {
        if (system == null || system.isBlank()) return;
        List<Ref<EntityStore>> viewers = new ArrayList<>();
        store.getResource(EntityModule.get().getPlayerSpatialResourceType()).getSpatialStructure().collect(at, 64, viewers);
        if (viewers.isEmpty()) return;
        ParticleUtil.spawnParticleEffect(system, at, 0f, 0f, 0f, 1f, color, viewers, store);
    }

    private void title(String primary, String secondary) {
        EventTitleUtil.showEventTitleToPlayer(playerRef, Message.raw(primary), Message.raw(secondary == null ? "" : secondary), EventTitleStyle.Major);
    }

    private void message(String text) {
        playerRef.sendMessage(Message.raw(text));
    }


    private MapLayout.Spot nearestSpot(Vector3d pp) {
        MapLayout.Spot best = null;
        for (MapLayout.Spot s : layout.spots) {
            if (best == null || s.distanceTo(pp.x, pp.y, pp.z) < best.distanceTo(pp.x, pp.y, pp.z)) best = s;
        }
        return best;
    }

    private String regionName(double x, double y, double z) {
        MapLayout.Region r = layout.regionAt(x, y, z);
        return r == null ? "" : r.name;
    }

    private static Vector3d position(Store<EntityStore> store, Ref<EntityStore> ref) {
        TransformComponent t = store.getComponent(ref, TransformComponent.getComponentType());
        return t == null ? null : new Vector3d(t.getPosition());
    }

    private static float yaw(Store<EntityStore> store, Ref<EntityStore> ref) {
        HeadRotation head = store.getComponent(ref, HeadRotation.getComponentType());
        return head == null ? 0f : head.getRotation().yaw();
    }

    private static String fmt(Vector3d v) {
        return v == null ? "-" : String.format("%.0f %.0f %.0f", v.x, v.y, v.z);
    }
}
