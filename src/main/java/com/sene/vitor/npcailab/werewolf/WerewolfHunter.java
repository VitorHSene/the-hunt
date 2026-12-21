package com.sene.vitor.npcailab.werewolf;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.sene.vitor.npcailab.survival.MapLayout;
import com.sene.vitor.npcailab.survival.hunter.HunterBrain;
import org.joml.Vector3d;

import java.util.UUID;

/**
 * Plugs the werewolf into a survival match as its hunter.
 * The wolf spawns at the den after spawnDelaySeconds, not at match start.
 */
final class WerewolfHunter implements HunterBrain {

    private final Werewolf wolf;
    private MapLayout layout;
    private boolean spawned;

    WerewolfHunter(Werewolf wolf) {
        this.wolf = wolf;
    }

    @Override
    public void start(World world, Store<EntityStore> store, MapLayout layout, UUID player) {
        this.layout = layout;
        spawned = false;
    }

    @Override
    public void tick(World world, Store<EntityStore> store, double secondsSinceStart) {
        if (spawned || secondsSinceStart < wolf.config().spawnDelaySeconds) return;
        spawned = true;
        MapLayout.Spot den = layout.first(MapLayout.Type.den);
        if (den == null) wolf.warn("no den spot, no werewolf");
        else wolf.spawn(store, new Vector3d(den.x, den.y, den.z), den.yaw);
    }

    @Override
    public void stop(World world, Store<EntityStore> store) {
        wolf.despawn(store);
        spawned = false;
    }

    @Override
    public Ref<EntityStore> hunter() {
        return wolf.wolf();
    }

    @Override
    public boolean onHit(UUID player, boolean hidden) {
        wolf.log("attack landed on the match player%s", hidden ? " (hidden: ignored)" : ": caught");
        if (!hidden) wolf.catchPlayer(player);
        return true;
    }
}
