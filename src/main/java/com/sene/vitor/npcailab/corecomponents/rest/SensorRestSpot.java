package com.sene.vitor.npcailab.corecomponents.rest;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.modules.entity.EntityModule;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.npc.asset.builder.BuilderSupport;
import com.hypixel.hytale.server.npc.corecomponents.SensorBase;
import com.hypixel.hytale.server.npc.components.NPCComponent;
import com.hypixel.hytale.server.npc.instructions.ExecutionSupport;
import com.hypixel.hytale.server.npc.sensorinfo.InfoProvider;
import com.hypixel.hytale.server.npc.sensorinfo.PositionProvider;
import com.sene.vitor.npcailab.corecomponents.rest.builders.BuilderSensorRestSpot;
import com.sene.vitor.npcailab.rest.RestSpots;
import org.joml.Vector3d;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

public class SensorRestSpot extends SensorBase {

    private static final Vector3d NONE = new Vector3d(Double.NaN, Double.NaN, Double.NaN);

    private final double radius, arriveDistance, packWeight, packRange;
    private final int samples, coverHeight;
    private final PositionProvider positionProvider = new PositionProvider();
    private final AtomicReference<Vector3d> chosen = new AtomicReference<>();
    private volatile boolean choosing;
    private long chosenAtMillis;

    public SensorRestSpot(@Nonnull BuilderSensorRestSpot builder, @Nonnull BuilderSupport support) {
        super(builder);
        this.radius = builder.getSearchRadius(support);
        this.arriveDistance = builder.getArriveDistance(support);
        this.packWeight = builder.getPackWeight(support);
        this.packRange = builder.getPackRange(support);
        this.samples = builder.getSamples(support);
        this.coverHeight = builder.getCoverHeight(support);
    }

    @Override
    public boolean matches(@Nonnull Ref<EntityStore> ref, @Nonnull ExecutionSupport executionSupport, double dt,
                           @Nonnull Store<EntityStore> store) {
        if (!super.matches(ref, executionSupport, dt, store)) return clear();
        TransformComponent transform = store.getComponent(ref, TransformComponent.getComponentType());
        if (transform == null) return clear();
        Vector3d me = transform.getPosition();
        long now = System.currentTimeMillis();

        Vector3d spot = chosen.get();
        if (spot == null || now - chosenAtMillis > 30_000) {
            if (!choosing) choose(ref, me, store, now);
            return provide(new Vector3d(me));
        }
        if (spot == NONE || Math.hypot(me.x - spot.x, me.z - spot.z) < arriveDistance) {
            chosen.set(null);
            return clear();
        }
        return provide(spot);
    }

    private void choose(Ref<EntityStore> ref, Vector3d me, Store<EntityStore> store, long now) {
        choosing = true;
        List<Vector3d> mates = packmatePositions(ref, me, store);
        Vector3d around = new Vector3d(me);
        World world = store.getExternalData().getWorld();
        world.execute(() -> {
            Vector3d spot = RestSpots.find(world, around, mates, radius, samples, coverHeight, packWeight);
            chosenAtMillis = now;
            chosen.set(spot == null ? NONE : spot);
            choosing = false;
        });
    }

    private List<Vector3d> packmatePositions(Ref<EntityStore> self, Vector3d me, Store<EntityStore> store) {
        List<Vector3d> out = new ArrayList<>();
        NPCComponent selfNpc = store.getComponent(self, NPCComponent.getComponentType());
        if (selfNpc == null) return out;
        List<Ref<EntityStore>> near = new ArrayList<>();
        store.getResource(EntityModule.get().getEntitySpatialResourceType()).getSpatialStructure().collect(me,
                packRange, near);
        for (Ref<EntityStore> other : near) {
            if (other.equals(self) || !other.isValid()) continue;
            NPCComponent npc = store.getComponent(other, NPCComponent.getComponentType());
            TransformComponent t = store.getComponent(other, TransformComponent.getComponentType());
            if (npc != null && t != null && selfNpc.getRoleName().equals(npc.getRoleName())) out.add(new Vector3d(t.getPosition()));
        }
        return out;
    }

    private boolean provide(Vector3d position) {
        positionProvider.setTarget(position);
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
