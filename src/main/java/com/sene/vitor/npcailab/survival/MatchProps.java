package com.sene.vitor.npcailab.survival;

import com.hypixel.hytale.component.AddReason;
import com.hypixel.hytale.component.Holder;
import com.hypixel.hytale.component.NonSerialized;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.RemoveReason;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.math.vector.Rotation3f;
import com.hypixel.hytale.server.core.HytaleServer;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.modules.entity.DespawnComponent;
import com.hypixel.hytale.server.core.modules.entity.item.ItemComponent;
import com.hypixel.hytale.server.core.modules.entity.item.PreventPickup;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.npc.NPCPlugin;
import com.sene.vitor.npcailab.survival.MapLayout.Spot;
import com.sene.vitor.npcailab.survival.MapLayout.Type;
import com.sene.vitor.npcailab.survival.Match.State;
import com.sene.vitor.npcailab.survival.SurvivalEvents.NoiseSource;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * The things on the map a match plays with: key markers, rubble to pick up, thrown rubble in flight,
 * bat roosts, and the old door's seal.
 *
 * <p>Every entity spawned here is non-serialized and tracked, so a reset removes all of it and a
 * restart never finds leftovers in the saved world. A thrown rock counts as landed once it stops or
 * stops falling, then breaks with a sound and a noise the wolf can hear.
 */
final class MatchProps {

    private record Thrown(Ref<EntityStore> ref, String item, UUID thrower, long startNanos, Vector3d last,
            double lastDy) {}

    private final SurvivalMode mode;
    private final Random random;
    private final List<Thrown> thrown = new ArrayList<>();
    private final Map<Spot, Ref<EntityStore>> keyEntities = new HashMap<>();
    private final Set<Spot> throwablesLeft = new HashSet<>();
    private final Map<Spot, Long> batsUntil = new HashMap<>();
    private final List<Ref<EntityStore>> batsSpawned = new ArrayList<>();

    MatchProps(SurvivalMode mode, Random random) {
        this.mode = mode;
        this.random = random;
    }

    Set<Spot> throwablesLeft() {
        return throwablesLeft;
    }

    void prepare(World w, Store<EntityStore> store) {
        clear(store);
        throwablesLeft.clear();
        for (Spot s : mode.layout().spots) if (s.type == Type.throwable && !s.block.isEmpty()) throwablesLeft.add(s);
        List<Spot> keys = mode.match().remainingKeys();
        furnish(w).thenRunAsync(() -> {
            if (mode.match().state() == State.LOBBY) return;
            for (Spot key : keys) {
                Ref<EntityStore> ref = spawnMarkerItem(store, mode.config().keyItem,
                        new Vector3d(key.x, key.y + 0.3, key.z));
                if (ref != null) keyEntities.put(key, ref);
            }
            mode.log("map: %d throwables, %d keys spawned at %s", throwablesLeft.size(), keyEntities.size(),
                    keys.stream().map(Spot::describe).toList());
        }, w);
    }

    CompletableFuture<Void> furnish(World w) {
        List<int[]> cells = new ArrayList<>();
        for (Spot s : mode.layout().spots) if (!s.block.isEmpty()
                || s.type == Type.key) cells.add(new int[]{s.bx(), s.by(), s.bz()});
        return MapBlocks.withChunks(w, cells, () -> {
            int placed = 0, kept = 0, blocked = 0;
            for (Spot s : mode.layout().spots) {
                if (s.block.isEmpty() || s.type == Type.door) continue;
                String here = MapBlocks.blockAt(w, s.bx(), s.by(), s.bz());
                if (s.block.equals(here)) kept++;
                else if (MapBlocks.setBlockIfFree(w, s.bx(), s.by(), s.bz(), s.block, s.rotation)) placed++;
                else blocked++;
            }
            sealDoor(w, true);
            mode.log("map: spot blocks %d placed, %d already there, %d cells not free", placed, kept, blocked);
        });
    }

    void sealDoor(World w, boolean seal) {
        for (Spot door : mode.layout().spots(Type.door)) {
            if (door.block.isEmpty()) continue;
            int n = 0;
            for (int x = 0; x < Math.max(1, door.sx); x++)
                for (int y = 0; y < Math.max(1, door.sy); y++)
                    for (int z = 0; z < Math.max(1, door.sz); z++)
                        if (MapBlocks.setBlock(w, door.bx() + x, door.by() + y, door.bz() + z,
                                seal ? door.block : "Empty", 0)) n++;
            if (n > 0) mode.log("door: %s %d cells at %s", seal ? "sealed" : "opened", n, door.describe());
        }
    }

    void clear(Store<EntityStore> store) {
        for (Ref<EntityStore> r : keyEntities.values()) if (r.isValid()) store.removeEntity(r, RemoveReason.REMOVE);
        keyEntities.clear();
        for (Thrown t : thrown) if (t.ref().isValid()) store.removeEntity(t.ref(), RemoveReason.REMOVE);
        thrown.clear();
        for (Ref<EntityStore> r : batsSpawned) if (r.isValid()) store.removeEntity(r, RemoveReason.REMOVE);
        batsSpawned.clear();
    }

    void forgetBats() {
        batsUntil.clear();
    }

    void removeKeyMarker(Store<EntityStore> store, Spot key) {
        Ref<EntityStore> marker = keyEntities.remove(key);
        if (marker != null && marker.isValid()) store.removeEntity(marker, RemoveReason.REMOVE);
    }

    void pickUp(World w, Store<EntityStore> store, Ref<EntityStore> ref, PlayerRef playerRef, Spot spot) {
        String item = spot.block.isEmpty() ? spot.kind : spot.block;
        if (item.isEmpty()) return;
        String here = MapBlocks.blockAt(w, spot.bx(), spot.by(), spot.bz());
        if (item.equals(here)) MapBlocks.setBlock(w, spot.bx(), spot.by(), spot.bz(), "Empty", 0);
        throwablesLeft.remove(spot);
        var config = mode.config();
        PlayerKit.give(store, ref, config.throwItem.isBlank() ? item : config.throwItem, 1);
        mode.log("throwable: %s picked up %s at %s", playerRef.getUsername(), item, spot.describe());
    }

    void trackThrown(Ref<EntityStore> ref, String item, UUID thrower) {
        Vector3d at = SurvivalFx.position(ref.getStore(), ref);
        thrown.add(new Thrown(ref, item, thrower, System.nanoTime(), at == null ? new Vector3d() : at, 0));
        mode.log("throw: %s threw %s", thrower, item);
    }

    void tickThrown(World w, Store<EntityStore> store, long now) {
        var config = mode.config();
        for (int i = thrown.size() - 1; i >= 0; i--) {
            Thrown t = thrown.get(i);
            Vector3d p = t.ref().isValid() ? SurvivalFx.position(store, t.ref()) : null;
            double age = (now - t.startNanos()) / 1e9;
            double dy = p == null ? 0 : p.y - t.last().y;
            boolean landed = p != null && age > 0.15 && (p.distance(t.last()) < 0.03
                    || (t.lastDy() < -0.01 && dy > -0.005));
            if (p != null && !landed && age < config.throwMaxSeconds) {
                thrown.set(i, new Thrown(t.ref(), t.item(), t.thrower(), t.startNanos(), p, dy));
                continue;
            }
            thrown.remove(i);
            Vector3d at = p == null ? t.last() : p;
            if (t.ref().isValid()) store.removeEntity(t.ref(), RemoveReason.REMOVE);
            SurvivalFx.sound(store, config.throwBreakSound, at);
            SurvivalFx.particle(store, config.throwBreakParticle, new Vector3d(at.x, at.y + 0.3, at.z), null, 48);
            mode.log("throw: %s broke at %.1f %.1f %.1f after %.1fs", t.item(), at.x, at.y, at.z, age);
            mode.noise(w, at, config.throwNoise, NoiseSource.THROW, t.thrower());
        }
    }

    void tickBats(World w, Store<EntityStore> store, Vector3d pos, UUID uuid, long now) {
        var config = mode.config();
        for (Spot roost : mode.layout().spots(Type.bats)) {
            if (roost.distanceTo(pos.x, pos.y, pos.z) > SurvivalFx.radius(roost, config.batsRadius)) continue;
            if (batsUntil.getOrDefault(roost, 0L) > now) continue;
            batsUntil.put(roost, now + (long) (config.batsCooldownSeconds * 1e9));
            disturbBats(w, store, roost, uuid);
        }
    }

    private void disturbBats(World w, Store<EntityStore> store, Spot roost, UUID uuid) {
        var config = mode.config();
        Vector3d at = new Vector3d(roost.x, roost.y + 1.5, roost.z);
        int n = 0;
        for (int i = 0; i < config.batsCount; i++) {
            Vector3d p = new Vector3d(at.x + random.nextDouble() - 0.5, at.y + random.nextDouble(),
                    at.z + random.nextDouble() - 0.5);
            var spawned = NPCPlugin.get().spawnNPC(store, config.batsRole, null, p,
                    new Rotation3f(0f, (float) (random.nextDouble() * Math.PI * 2), 0f));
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
        SurvivalFx.sound(store, config.batsSound, at);
        mode.log("bats: disturbed at %s, %d bats", roost.describe(), n);
        mode.noise(w, at, config.batsNoise, NoiseSource.BATS, uuid);
        SurvivalEvents.fire(new SurvivalEvents.BatsEvent(at, uuid));
    }

    private Ref<EntityStore> spawnMarkerItem(Store<EntityStore> store, String item, Vector3d at) {
        Holder<EntityStore> holder = ItemComponent.generateItemDrop(store, new ItemStack(item, 1), at,
                Rotation3f.IDENTITY, 0f, 0f, 0f);
        if (holder == null) {
            mode.warn("could not create item %s", item);
            return null;
        }
        holder.addComponent(PreventPickup.getComponentType(), PreventPickup.INSTANCE);
        holder.tryRemoveComponent(DespawnComponent.getComponentType());
        holder.addComponent(EntityStore.REGISTRY.getNonSerializedComponentType(), NonSerialized.get());
        return store.addEntity(holder, AddReason.SPAWN);
    }
}
