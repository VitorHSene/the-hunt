package com.sene.vitor.npcailab.survival.hunter;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.sene.vitor.npcailab.survival.MapLayout;

import java.util.UUID;

public final class NoHunter implements HunterBrain {
    @Override public void start(World world, Store<EntityStore> store, MapLayout layout, UUID player) {}
    @Override public void stop(World world, Store<EntityStore> store) {}
    @Override public Ref<EntityStore> hunter() { return null; }
}
