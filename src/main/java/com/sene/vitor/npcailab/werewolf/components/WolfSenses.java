package com.sene.vitor.npcailab.werewolf.components;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.SoundCategory;
import com.hypixel.hytale.server.core.asset.type.soundevent.config.SoundEvent;
import com.hypixel.hytale.server.core.entity.movement.MovementStatesComponent;
import com.hypixel.hytale.server.core.modules.entity.component.HeadRotation;
import com.hypixel.hytale.server.core.modules.entity.component.ModelComponent;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.time.WorldTimeResource;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.SoundUtil;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.npc.components.NPCComponent;
import com.hypixel.hytale.server.spawning.util.LightRangePredicate;
import com.sene.vitor.npcailab.nav.WalkGrid;
import com.sene.vitor.npcailab.survival.Match;
import com.sene.vitor.npcailab.survival.Survival;
import org.joml.Vector3d;

import java.util.UUID;

/**
 * Shared helpers for the wolf's sensors and actions: target, positions, eye height, light, crouching
 * and movement.
 * During a running match the only target is the match player; otherwise it is the nearest player, for
 * testing outside a match.
 */
final class WolfSenses {

    private WolfSenses() {}

    static Ref<EntityStore> target(Ref<EntityStore> wolf, Store<EntityStore> store, double range) {
        UUID uuid = Survival.matchPlayer();
        if (uuid != null && Survival.state() == Match.State.RUNNING) {
            PlayerRef p = Universe.get().getPlayer(uuid);
            Ref<EntityStore> ref = p == null ? null : p.getReference();
            return ref != null && ref.isValid() && ref.getStore() == store ? ref : null;
        }
        Vector3d at = position(store, wolf);
        Ref<EntityStore> best = null;
        double bestD = range;
        for (PlayerRef p : Universe.get().getPlayers()) {
            Ref<EntityStore> ref = p.getReference();
            if (ref == null || !ref.isValid() || ref.getStore() != store) continue;
            Vector3d pp = position(store, ref);
            if (at == null || pp == null) continue;
            double d = pp.distance(at);
            if (d < bestD) {
                bestD = d;
                best = ref;
            }
        }
        return best;
    }

    static boolean seenByAPlayer(Store<EntityStore> store, WalkGrid grid, Vector3d at, double range) {
        for (PlayerRef p : Universe.get().getPlayers()) {
            Ref<EntityStore> r = p.getReference();
            if (r == null || !r.isValid() || r.getStore() != store) continue;
            Vector3d pp = position(store, r);
            if (pp == null || pp.distance(at) > range) continue;
            if (grid.blocks().clearLine(pp.x, pp.y + 1.6, pp.z, at.x, at.y + 1.0, at.z, true)) return true;
        }
        return false;
    }

    static void sound(String id, double x, double y, double z, Store<EntityStore> store) {
        int index = id == null || id.isBlank() ? -1 : SoundEvent.getAssetMap().getIndex(id);
        if (index >= 0) SoundUtil.playSoundEvent3d(index, SoundCategory.SFX, x, y, z, store);
    }

    static boolean moveTo(Store<EntityStore> store, Ref<EntityStore> ref, double x, double y, double z) {
        var npc = store.getComponent(ref, NPCComponent.getComponentType());
        if (npc == null) return false;
        npc.moveTo(ref, x, y, z, store);
        return true;
    }

    static UUID uuid(Store<EntityStore> store, Ref<EntityStore> player) {
        if (player == null) return null;
        PlayerRef p = store.getComponent(player, PlayerRef.getComponentType());
        if (p != null) return p.getUuid();
        for (PlayerRef online : Universe.get().getPlayers()) if (player.equals(online.getReference())) return online.getUuid();
        return null;
    }

    static String name(Store<EntityStore> store, Ref<EntityStore> ref) {
        if (ref == null || !ref.isValid()) return "nobody";
        UUID uuid = uuid(store, ref);
        PlayerRef p = uuid == null ? null : Universe.get().getPlayer(uuid);
        if (p != null) return p.getUsername();
        var npc = store.getComponent(ref, NPCComponent.getComponentType());
        return npc != null ? npc.getRoleName() : "entity " + ref.getIndex();
    }

    static boolean noPlayerRefComponent(Store<EntityStore> store, Ref<EntityStore> player) {
        return player != null && store.getComponent(player, PlayerRef.getComponentType()) == null;
    }

    static Vector3d position(Store<EntityStore> store, Ref<EntityStore> ref) {
        TransformComponent t = store.getComponent(ref, TransformComponent.getComponentType());
        return t == null ? null : new Vector3d(t.getPosition());
    }

    static double eyeHeight(Store<EntityStore> store, Ref<EntityStore> ref) {
        return ModelComponent.getEyeHeight(ref, store);
    }

    static float headYaw(Store<EntityStore> store, Ref<EntityStore> ref) {
        HeadRotation h = store.getComponent(ref, HeadRotation.getComponentType());
        return h == null ? 0f : h.getRotation().yaw();
    }

    static double angleTo(float yaw, double dx, double dz) {
        double len = Math.hypot(dx, dz);
        if (len < 1e-6) return 0;
        double cos = (-Math.sin(yaw) * dx + -Math.cos(yaw) * dz) / len;
        return Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, cos))));
    }

    static boolean crouching(Store<EntityStore> store, Ref<EntityStore> ref) {
        MovementStatesComponent m = store.getComponent(ref, MovementStatesComponent.getComponentType());
        return m != null && (m.getMovementStates().crouching || m.getMovementStates().forcedCrouching);
    }

    static int light(Store<EntityStore> store, Vector3d at) {
        World world = store.getExternalData().getWorld();
        int x = (int) Math.floor(at.x), y = (int) Math.floor(at.y), z = (int) Math.floor(at.z);
        Ref<ChunkStore> section = world.getChunkStore().getChunkSectionReferenceAtBlock(x, y, z);
        if (section == null || !section.isValid()) return 15;
        BlockSection blocks = world.getChunkStore().getStore().getComponent(section, BlockSection.getComponentType());
        if (blocks == null) return 15;
        WorldTimeResource time = store.getResource(WorldTimeResource.getResourceType());
        return LightRangePredicate.calculateLightValue(blocks, x, y, z, time == null ? 1 : time.getSunlightFactor());
    }
}
