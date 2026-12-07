package com.sene.vitor.npcailab.systems;

import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.system.tick.TickingSystem;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.sene.vitor.npcailab.Perf;
import com.sene.vitor.npcailab.survival.Survival;

import javax.annotation.Nonnull;

public final class PerfTickSystem extends TickingSystem<EntityStore> {

    @Override
    public void tick(float dt, int systemIndex, @Nonnull Store<EntityStore> store) {
        if (!Perf.on()) return;
        World world = Survival.world();
        if (world != null && world.getEntityStore().getStore() == store) Perf.endTick();
    }
}
