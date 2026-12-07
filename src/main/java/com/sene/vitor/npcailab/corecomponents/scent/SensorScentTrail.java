package com.sene.vitor.npcailab.corecomponents.scent;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.npc.asset.builder.BuilderSupport;
import com.hypixel.hytale.server.npc.corecomponents.SensorBase;
import com.hypixel.hytale.server.npc.instructions.ExecutionSupport;
import com.hypixel.hytale.server.npc.sensorinfo.InfoProvider;
import com.hypixel.hytale.server.npc.sensorinfo.PositionProvider;
import com.sene.vitor.npcailab.corecomponents.scent.builders.BuilderSensorScentTrail;
import com.sene.vitor.npcailab.scent.ScentTrails;
import org.joml.Vector3d;

import javax.annotation.Nonnull;

public class SensorScentTrail extends SensorBase {

    private final double range, arriveDistance, lifetimeSeconds;
    private final PositionProvider positionProvider = new PositionProvider();

    public SensorScentTrail(@Nonnull BuilderSensorScentTrail builder, @Nonnull BuilderSupport support) {
        super(builder);
        this.range = builder.getRange(support);
        this.arriveDistance = builder.getArriveDistance(support);
        this.lifetimeSeconds = builder.getLifetimeSeconds(support);
    }

    @Override
    public boolean matches(@Nonnull Ref<EntityStore> ref, @Nonnull ExecutionSupport executionSupport, double dt,
                           @Nonnull Store<EntityStore> store) {
        if (!super.matches(ref, executionSupport, dt, store)) return clear();
        TransformComponent transform = store.getComponent(ref, TransformComponent.getComponentType());
        if (transform == null) return clear();
        Vector3d me = transform.getPosition();
        long after = ScentTrails.followedUpTo(ref);

        ScentTrails.ScentPoint freshest = null;
        for (ScentTrails.ScentPoint p : ScentTrails.fresh(store.getExternalData().getWorld().getName(),
                lifetimeSeconds)) {
            if (p.laidAtMillis() <= after || me.distance(p.position()) > range) continue;
            if (freshest == null || p.laidAtMillis() > freshest.laidAtMillis()) freshest = p;
        }
        if (freshest == null) return clear();
        if (me.distance(freshest.position()) < arriveDistance) {
            ScentTrails.reached(ref, freshest.laidAtMillis());
            return clear();
        }
        positionProvider.setTarget(new Vector3d(freshest.position()));
        return true;
    }

    private boolean clear() {
        positionProvider.clear();
        return false;
    }

    @Override
    public InfoProvider getSensorInfo() {
        return positionProvider;
    }
}
