package com.sene.vitor.npcailab.corecomponents.rest.builders;

import com.google.gson.JsonElement;
import com.hypixel.hytale.server.npc.asset.builder.Builder;
import com.hypixel.hytale.server.npc.asset.builder.BuilderDescriptorState;
import com.hypixel.hytale.server.npc.asset.builder.BuilderSupport;
import com.hypixel.hytale.server.npc.asset.builder.Feature;
import com.hypixel.hytale.server.npc.asset.builder.holder.DoubleHolder;
import com.hypixel.hytale.server.npc.asset.builder.validators.DoubleSingleValidator;
import com.hypixel.hytale.server.npc.corecomponents.builders.BuilderSensorBase;
import com.hypixel.hytale.server.npc.instructions.Sensor;
import com.sene.vitor.npcailab.corecomponents.rest.SensorRestSpot;

import javax.annotation.Nonnull;

public class BuilderSensorRestSpot extends BuilderSensorBase {

    public static final String TYPE = "RestSpot";

    private final DoubleHolder searchRadius = new DoubleHolder();
    private final DoubleHolder samples = new DoubleHolder();
    private final DoubleHolder coverHeight = new DoubleHolder();
    private final DoubleHolder packWeight = new DoubleHolder();
    private final DoubleHolder packRange = new DoubleHolder();
    private final DoubleHolder arriveDistance = new DoubleHolder();

    @Nonnull
    @Override
    public String getShortDescription() {
        return "A good place nearby to lie down";
    }

    @Nonnull
    @Override
    public String getLongDescription() {
        return "Samples standing spots within SearchRadius and scores them: covered from above (shade, leaves) first, "
                + "near packmates next, far walks cost a little. Matches with the chosen spot until the NPC reaches it.";
    }

    @Nonnull
    @Override
    public Sensor build(@Nonnull BuilderSupport builderSupport) {
        return new SensorRestSpot(this, builderSupport);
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
        getDouble(data, "SearchRadius", searchRadius, 10, DoubleSingleValidator.greater0(), s,
                "How far to look for a place", null);
        getDouble(data, "Samples", samples, 24, DoubleSingleValidator.greater0(), s, "Spots tried", null);
        getDouble(data, "CoverHeight", coverHeight, 6, DoubleSingleValidator.greater0(), s,
                "Blocks above the head checked for cover", null);
        getDouble(data, "PackWeight", packWeight, 0.5, DoubleSingleValidator.greaterEqual0(), s,
                "How much lying near packmates counts against cover (1)", null);
        getDouble(data, "PackRange", packRange, 16, DoubleSingleValidator.greater0(), s,
                "Packmates (same role) considered within this range", null);
        getDouble(data, "ArriveDistance", arriveDistance, 1.2, DoubleSingleValidator.greater0(), s,
                "The place counts as reached this close", null);
        provideFeature(Feature.Position);
        return this;
    }

    public double getSearchRadius(@Nonnull BuilderSupport support) { return searchRadius.get(support.getExecutionContext()); }
    public int getSamples(@Nonnull BuilderSupport support) { return (int) Math.round(samples.get(support.getExecutionContext())); }
    public int getCoverHeight(@Nonnull BuilderSupport support) { return (int) Math.round(coverHeight.get(support.getExecutionContext())); }
    public double getPackWeight(@Nonnull BuilderSupport support) { return packWeight.get(support.getExecutionContext()); }
    public double getPackRange(@Nonnull BuilderSupport support) { return packRange.get(support.getExecutionContext()); }
    public double getArriveDistance(@Nonnull BuilderSupport support) { return arriveDistance.get(support.getExecutionContext()); }
}
