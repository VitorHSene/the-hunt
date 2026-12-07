package com.sene.vitor.npcailab.corecomponents.novelty;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.npc.asset.builder.BuilderSupport;
import com.hypixel.hytale.server.npc.corecomponents.SensorBase;
import com.hypixel.hytale.server.npc.components.NPCComponent;
import com.hypixel.hytale.logger.HytaleLogger;
import java.util.logging.Level;
import com.hypixel.hytale.server.npc.instructions.ExecutionSupport;
import com.hypixel.hytale.server.npc.sensorinfo.InfoProvider;
import com.hypixel.hytale.server.npc.sensorinfo.PositionProvider;
import com.sene.vitor.npcailab.corecomponents.novelty.builders.BuilderSensorNovelThing;
import com.sene.vitor.npcailab.novelty.NoveltyMemory;
import org.joml.Vector3d;

import javax.annotation.Nonnull;

public class SensorNovelThing extends SensorBase {

    private static final HytaleLogger LOGGER = HytaleLogger.forEnclosingClass();

    private final String phase;
    private final double range, circleTime, orbitRadius, angularStep, fearDistance, inspectTime, noveltySeconds;
    private final PositionProvider positionProvider = new PositionProvider();
    private long lastTraceMillis;

    public SensorNovelThing(@Nonnull BuilderSensorNovelThing builder, @Nonnull BuilderSupport support) {
        super(builder);
        this.phase = builder.getPhase(support);
        this.range = builder.getRange(support);
        this.circleTime = builder.getCircleTime(support);
        this.orbitRadius = builder.getOrbitRadius(support);
        this.angularStep = Math.toRadians(builder.getOrbitStepDegrees(support));
        this.fearDistance = builder.getFearDistance(support);
        this.inspectTime = builder.getInspectTime(support);
        this.noveltySeconds = builder.getNoveltySeconds(support);
    }

    @Override
    public boolean matches(@Nonnull Ref<EntityStore> ref, @Nonnull ExecutionSupport executionSupport, double dt,
                           @Nonnull Store<EntityStore> store) {
        if (!super.matches(ref, executionSupport, dt, store)) return clear();
        TransformComponent transform = store.getComponent(ref, TransformComponent.getComponentType());
        if (transform == null) return clear();
        Vector3d me = transform.getPosition();
        String world = store.getExternalData().getWorld().getName();
        NoveltyMemory.Acquaintance known = NoveltyMemory.of(ref);
        boolean fear = phase.equals("Fear");

        NoveltyMemory.NovelThing nearest = null;
        double best = fear ? fearDistance : range;
        for (NoveltyMemory.NovelThing thing : NoveltyMemory.fresh(world, noveltySeconds)) {
            if (thing.fearful() != fear || (!fear && known.inspected.contains(thing.key()))) continue;
            double d = me.distance(thing.position());
            if (d < best) {
                best = d;
                nearest = thing;
            }
        }
        trace(ref, store, world, nearest, nearest == null ? -1 : best);
        if (nearest == null) return clear();
        Vector3d at = nearest.position();
        double away = Math.atan2(me.z - at.z, me.x - at.x);

        if (fear) {
            double r = fearDistance + 2;
            return provide(new Vector3d(at.x + Math.cos(away) * r, me.y, at.z + Math.sin(away) * r));
        }

        long now = System.currentTimeMillis();
        long noticed = known.noticedAtMillis.computeIfAbsent(nearest.key(), k -> now);
        boolean circling = now - noticed < circleTime * 1000;
        if (phase.equals("Circle")) {
            if (!circling) return clear();
            double next = away + angularStep;
            return provide(new Vector3d(at.x + Math.cos(next) * orbitRadius, me.y,
                    at.z + Math.sin(next) * orbitRadius));
        }
        if (circling) return clear();
        if (Math.hypot(me.x - at.x, me.z - at.z) < 2) {
            if (known.inspectStartMillis == 0) known.inspectStartMillis = now;
            if (now - known.inspectStartMillis >= inspectTime * 1000) {
                known.inspected.add(nearest.key());
                known.inspectStartMillis = 0;
                return clear();
            }
        }
        return provide(new Vector3d(at));
    }

    private void trace(Ref<EntityStore> ref, Store<EntityStore> store, String world, NoveltyMemory.NovelThing nearest,
            double distance) {
        long now = System.currentTimeMillis();
        if (now - lastTraceMillis < 2000) return;
        lastTraceMillis = now;
        NPCComponent npc = store.getComponent(ref, NPCComponent.getComponentType());
        String who = npc == null ? "?" : npc.getRoleName();
        if (nearest == null) {
            LOGGER.at(Level.INFO).log("[NpcAiLab] novelty: %s %s sees nothing (%d new in %s)", who, phase,
                    NoveltyMemory.fresh(world, noveltySeconds).size(), world);
        } else {
            LOGGER.at(Level.INFO).log("[NpcAiLab] novelty: %s %s -> %s at %.1f blocks", who, phase, nearest.blockId(),
                    distance);
        }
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
