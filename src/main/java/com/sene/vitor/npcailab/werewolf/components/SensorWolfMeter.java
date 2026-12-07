package com.sene.vitor.npcailab.werewolf.components;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.npc.asset.builder.BuilderSupport;
import com.hypixel.hytale.server.npc.corecomponents.SensorBase;
import com.hypixel.hytale.server.npc.instructions.ExecutionSupport;
import com.hypixel.hytale.server.npc.sensorinfo.InfoProvider;
import com.sene.vitor.npcailab.Perf;
import com.sene.vitor.npcailab.werewolf.WolfMind;
import com.sene.vitor.npcailab.werewolf.components.builders.BuilderSensorWolfMeter;

import javax.annotation.Nonnull;

public class SensorWolfMeter extends SensorBase {

    private final String meter;
    private final double min, max;

    public SensorWolfMeter(@Nonnull BuilderSensorWolfMeter b, @Nonnull BuilderSupport s) {
        super(b);
        meter = b.getMeter(s);
        min = b.getMin(s);
        max = b.getMax(s);
    }

    @Override
    public boolean matches(@Nonnull Ref<EntityStore> ref, @Nonnull ExecutionSupport support, double dt,
            @Nonnull Store<EntityStore> store) {
        long started = Perf.start();
        boolean result = evaluate(ref, support, dt, store);
        Perf.stop("WolfMeter", started);
        return result;
    }

    private boolean evaluate(@Nonnull Ref<EntityStore> ref, @Nonnull ExecutionSupport support, double dt,
            @Nonnull Store<EntityStore> store) {
        if (!super.matches(ref, support, dt, store)) return false;
        double v = WolfMind.of(ref).meter(meter);
        return v >= min && v < max;
    }

    @Override
    public InfoProvider getSensorInfo() {
        return null;
    }
}
