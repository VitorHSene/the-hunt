package com.sene.vitor.npcailab.corecomponents.hearing;

import org.joml.Vector3d;

import com.sene.vitor.npcailab.Perf;
import com.sene.vitor.npcailab.corecomponents.hearing.builders.BuilderSensorHeardNoise;
import com.sene.vitor.npcailab.hearing.NoiseMemory;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.npc.asset.builder.BuilderSupport;
import com.hypixel.hytale.server.npc.corecomponents.SensorBase;
import com.hypixel.hytale.server.npc.instructions.ExecutionSupport;
import com.hypixel.hytale.server.npc.sensorinfo.InfoProvider;
import com.hypixel.hytale.server.npc.sensorinfo.PositionProvider;

import javax.annotation.Nonnull;

public class SensorHeardNoise extends SensorBase {

    private final double minVolume;
    private final double maxAge;
    private final double lookHeight;
    private final int lookSlot;
    private final PositionProvider positionProvider = new PositionProvider();

    public SensorHeardNoise(@Nonnull BuilderSensorHeardNoise builder, @Nonnull BuilderSupport support) {
        super(builder);
        this.minVolume = builder.getMinVolume(support);
        this.maxAge = builder.getMaxAge(support);
        this.lookHeight = builder.getLookHeight(support);
        this.lookSlot = builder.getLookSlot(support);
    }

    @Override
    public boolean matches(@Nonnull Ref<EntityStore> ref, @Nonnull ExecutionSupport executionSupport, double dt,
                           @Nonnull Store<EntityStore> store) {
        long started = Perf.start();
        boolean result = evaluate(ref, executionSupport, dt, store);
        Perf.stop("HeardNoise", started);
        return result;
    }

    private boolean evaluate(@Nonnull Ref<EntityStore> ref, @Nonnull ExecutionSupport executionSupport, double dt,
                           @Nonnull Store<EntityStore> store) {
        NoiseMemory.listen(ref);
        if (!super.matches(ref, executionSupport, dt, store)) {
            positionProvider.clear();
            return false;
        }
        NoiseMemory.Heard heard = NoiseMemory.take(ref, minVolume, maxAge);
        if (heard == null) {
            positionProvider.clear();
            return false;
        }
        Vector3d at = heard.estimatedPosition();
        positionProvider.setTarget(at);
        if (lookSlot >= 0) executionSupport.getMarkedEntitySupport().getStoredPosition(lookSlot).set(at.x,
                at.y + lookHeight, at.z);
        return true;
    }

    @Override
    public InfoProvider getSensorInfo() {
        return positionProvider;
    }
}
