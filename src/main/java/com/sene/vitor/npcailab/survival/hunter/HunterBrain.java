package com.sene.vitor.npcailab.survival.hunter;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.sene.vitor.npcailab.survival.MapLayout;

import java.util.UUID;

public interface HunterBrain {

    void start(World world, Store<EntityStore> store, MapLayout layout, UUID player);

    default void tick(World world, Store<EntityStore> store, double secondsSinceStart) {}

    void stop(World world, Store<EntityStore> store);

    Ref<EntityStore> hunter();

    default boolean onHit(UUID player, boolean hidden) {
        return false;
    }
}
