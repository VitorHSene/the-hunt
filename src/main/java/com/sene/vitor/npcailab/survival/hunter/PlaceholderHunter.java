package com.sene.vitor.npcailab.survival.hunter;

import com.hypixel.hytale.component.NonSerialized;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.RemoveReason;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.math.vector.Rotation3f;
import com.hypixel.hytale.server.core.modules.entity.component.Invulnerable;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.npc.NPCPlugin;
import com.sene.vitor.npcailab.survival.MapLayout;
import com.sene.vitor.npcailab.survival.Survival;
import com.sene.vitor.npcailab.survival.SurvivalMode;
import org.joml.Vector3d;

import java.util.UUID;
import java.util.logging.Logger;

public final class PlaceholderHunter implements HunterBrain {

    private static final Logger LOG = Logger.getLogger("NpcAiLab");

    private final SurvivalMode mode;
    private Ref<EntityStore> wolf;
    private MapLayout layout;
    private boolean spawned;

    public PlaceholderHunter(SurvivalMode mode) {
        this.mode = mode;
    }

    @Override
    public void start(World world, Store<EntityStore> store, MapLayout layout, UUID player) {
        this.layout = layout;
        spawned = false;
    }

    @Override
    public void tick(World world, Store<EntityStore> store, double secondsSinceStart) {
        if (!spawned && secondsSinceStart >= mode.config().hunterSpawnDelaySeconds) {
            spawned = true;
            spawn(store);
        }
    }

    private void spawn(Store<EntityStore> store) {
        MapLayout.Spot den = layout.first(MapLayout.Type.den);
        if (den == null) {
            LOG.warning("[NpcAiLab] survival: placeholder hunter: no den spot, nothing spawned");
            return;
        }
        String role = mode.config().hunterRole;
        var result = NPCPlugin.get().spawnNPC(store, role, null, new Vector3d(den.x, den.y, den.z),
                new Rotation3f(0f, den.yaw, 0f));
        if (result == null) {
            LOG.warning("[NpcAiLab] survival: placeholder hunter: could not spawn " + role);
            return;
        }
        wolf = result.first();
        store.putComponent(wolf, Invulnerable.getComponentType(), Invulnerable.INSTANCE);
        store.putComponent(wolf, EntityStore.REGISTRY.getNonSerializedComponentType(), NonSerialized.get());
        LOG.info(String.format("[NpcAiLab] survival: placeholder hunter: %s spawned at the den %.0f %.0f %.0f", role,
                den.x, den.y, den.z));
    }

    @Override
    public void stop(World world, Store<EntityStore> store) {
        if (wolf != null && wolf.isValid()) {
            store.removeEntity(wolf, RemoveReason.REMOVE);
            LOG.info("[NpcAiLab] survival: placeholder hunter: despawned");
        }
        wolf = null;
        spawned = false;
    }

    @Override
    public Ref<EntityStore> hunter() {
        return wolf;
    }

    @Override
    public boolean onHit(UUID player, boolean hidden) {
        LOG.info("[NpcAiLab] survival: placeholder hunter: hit " + player + (hidden ? " (hidden, ignored)" : " -> caught"));
        if (!hidden) Survival.caught(player);
        return true;
    }
}
