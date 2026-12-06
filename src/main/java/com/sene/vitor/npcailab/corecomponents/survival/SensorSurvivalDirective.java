package com.sene.vitor.npcailab.corecomponents.survival;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.npc.asset.builder.BuilderSupport;
import com.hypixel.hytale.server.npc.corecomponents.SensorBase;
import com.hypixel.hytale.server.npc.instructions.ExecutionSupport;
import com.hypixel.hytale.server.npc.sensorinfo.EntityPositionProvider;
import com.hypixel.hytale.server.npc.sensorinfo.InfoProvider;
import com.hypixel.hytale.server.npc.sensorinfo.PositionProvider;
import com.sene.vitor.npcailab.corecomponents.survival.builders.BuilderSensorSurvivalDirective;
import com.sene.vitor.npcailab.survival.Directive;

import javax.annotation.Nonnull;

public class SensorSurvivalDirective extends SensorBase {

    private final String mode;
    private final boolean entityTarget;
    private final PositionProvider positionProvider;

    public SensorSurvivalDirective(@Nonnull BuilderSensorSurvivalDirective builder, @Nonnull BuilderSupport support) {
        super(builder);
        this.mode = builder.getMode(support);
        this.entityTarget = mode.equals(Directive.Mode.Chase.name());
        this.positionProvider = entityTarget ? new EntityPositionProvider() : new PositionProvider();
    }

    @Override
    public boolean matches(@Nonnull Ref<EntityStore> ref, @Nonnull ExecutionSupport executionSupport, double dt,
                           @Nonnull Store<EntityStore> store) {
        if (!super.matches(ref, executionSupport, dt, store)) return clear();
        Directive d = Directive.of(ref);
        if (d == null || (!mode.equals("Any") && !d.mode().name().equals(mode))) return clear();
        if (entityTarget) {
            if (d.entity() == null || positionProvider.setTarget(d.entity(), store) == null) return clear();
            return true;
        }
        if (d.target() == null) return clear();
        positionProvider.setTarget(d.target());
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
