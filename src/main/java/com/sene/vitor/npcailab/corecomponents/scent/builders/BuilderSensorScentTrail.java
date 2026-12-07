package com.sene.vitor.npcailab.corecomponents.scent.builders;

import com.google.gson.JsonElement;
import com.hypixel.hytale.server.npc.asset.builder.Builder;
import com.hypixel.hytale.server.npc.asset.builder.BuilderDescriptorState;
import com.hypixel.hytale.server.npc.asset.builder.BuilderSupport;
import com.hypixel.hytale.server.npc.asset.builder.Feature;
import com.hypixel.hytale.server.npc.asset.builder.holder.DoubleHolder;
import com.hypixel.hytale.server.npc.asset.builder.validators.DoubleSingleValidator;
import com.hypixel.hytale.server.npc.corecomponents.builders.BuilderSensorBase;
import com.hypixel.hytale.server.npc.instructions.Sensor;
import com.sene.vitor.npcailab.corecomponents.scent.SensorScentTrail;

import javax.annotation.Nonnull;

public class BuilderSensorScentTrail extends BuilderSensorBase {

    public static final String TYPE = "ScentTrail";

    private final DoubleHolder range = new DoubleHolder();
    private final DoubleHolder arriveDistance = new DoubleHolder();
    private final DoubleHolder lifetimeSeconds = new DoubleHolder();

    @Nonnull
    @Override
    public String getShortDescription() {
        return "The freshest point of a scent trail within smelling range";
    }

    @Nonnull
    @Override
    public String getLongDescription() {
        return "Scent trails are laid by players carrying smelly items (senses.properties scentItems). Matches with the "
                + "freshest point newer than the last one this NPC reached, so walking to it follows the trail.";
    }

    @Nonnull
    @Override
    public Sensor build(@Nonnull BuilderSupport builderSupport) {
        return new SensorScentTrail(this, builderSupport);
    }

    @Nonnull
    @Override
    public BuilderDescriptorState getBuilderDescriptorState() {
        return BuilderDescriptorState.Experimental;
    }

    @Nonnull
    @Override
    public Builder<Sensor> readConfig(@Nonnull JsonElement data) {
        BuilderDescriptorState s = BuilderDescriptorState.Experimental;
        getDouble(data, "Range", range, 20, DoubleSingleValidator.greater0(), s, "Smelling range", null);
        getDouble(data, "ArriveDistance", arriveDistance, 1.5, DoubleSingleValidator.greater0(), s,
                "A point counts as reached this close", null);
        getDouble(data, "LifetimeSeconds", lifetimeSeconds, 90, DoubleSingleValidator.greater0(), s,
                "Points older than this have faded", null);
        provideFeature(Feature.Position);
        return this;
    }

    public double getRange(@Nonnull BuilderSupport support) { return range.get(support.getExecutionContext()); }
    public double getArriveDistance(@Nonnull BuilderSupport support) { return arriveDistance.get(support.getExecutionContext()); }
    public double getLifetimeSeconds(@Nonnull BuilderSupport support) { return lifetimeSeconds.get(support.getExecutionContext()); }
}
