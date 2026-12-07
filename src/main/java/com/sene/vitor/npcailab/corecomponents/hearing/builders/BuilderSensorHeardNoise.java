package com.sene.vitor.npcailab.corecomponents.hearing.builders;

import com.sene.vitor.npcailab.corecomponents.hearing.SensorHeardNoise;

import com.google.gson.JsonElement;
import com.hypixel.hytale.server.npc.asset.builder.Builder;
import com.hypixel.hytale.server.npc.asset.builder.BuilderDescriptorState;
import com.hypixel.hytale.server.npc.asset.builder.BuilderSupport;
import com.hypixel.hytale.server.npc.asset.builder.Feature;
import com.hypixel.hytale.server.npc.asset.builder.holder.DoubleHolder;
import com.hypixel.hytale.server.npc.asset.builder.holder.StringHolder;
import com.hypixel.hytale.server.npc.asset.builder.validators.DoubleSingleValidator;
import com.hypixel.hytale.server.npc.corecomponents.builders.BuilderSensorBase;
import com.hypixel.hytale.server.npc.instructions.Sensor;

import javax.annotation.Nonnull;

public class BuilderSensorHeardNoise extends BuilderSensorBase {

    public static final String TYPE = "HeardNoise";

    private final DoubleHolder minVolume = new DoubleHolder();
    private final DoubleHolder maxAge = new DoubleHolder();
    private final DoubleHolder lookHeight = new DoubleHolder();
    private final StringHolder lookSlot = new StringHolder();

    @Nonnull
    @Override
    public String getShortDescription() {
        return "A noise this NPC heard, at its estimated position";
    }

    @Nonnull
    @Override
    public String getLongDescription() {
        return "Matches once per noise heard at or above MinVolume within the last MaxAge seconds. "
                + "Provides the estimated position on the floor, which is less precise the fainter the noise arrived. "
                + "LookSlot also gets that point raised by LookHeight, for a head that Watches it.";
    }

    @Nonnull
    @Override
    public Sensor build(@Nonnull BuilderSupport builderSupport) {
        return new SensorHeardNoise(this, builderSupport);
    }

    @Nonnull
    @Override
    public BuilderDescriptorState getBuilderDescriptorState() {
        return BuilderDescriptorState.Experimental;
    }

    @Nonnull
    @Override
    public Builder<Sensor> readConfig(@Nonnull JsonElement data) {
        getDouble(data, "MinVolume", minVolume, 0.1, DoubleSingleValidator.greaterEqual0(),
                BuilderDescriptorState.Experimental,
                "Quietest noise (0..1, as it arrived) that triggers the sensor", null);
        getDouble(data, "MaxAge", maxAge, 3, DoubleSingleValidator.greater0(), BuilderDescriptorState.Experimental,
                "Seconds a heard noise stays fresh enough to react to", null);
        getDouble(data, "LookHeight", lookHeight, 1.5, DoubleSingleValidator.greaterEqual0(),
                BuilderDescriptorState.Experimental,
                "LookSlot gets the noise point raised this much (1.5 = a standing person's head)", null);
        getString(data, "LookSlot", lookSlot, "", null, BuilderDescriptorState.Experimental,
                "Position slot for the raised look point; empty for none", null);
        provideFeature(Feature.Position);
        return this;
    }

    public double getMinVolume(@Nonnull BuilderSupport support) {
        return minVolume.get(support.getExecutionContext());
    }

    public double getMaxAge(@Nonnull BuilderSupport support) {
        return maxAge.get(support.getExecutionContext());
    }

    public double getLookHeight(@Nonnull BuilderSupport support) {
        return lookHeight.get(support.getExecutionContext());
    }

    public int getLookSlot(@Nonnull BuilderSupport support) {
        String name = lookSlot.get(support.getExecutionContext());
        return name == null || name.isEmpty() ? -1 : support.getPositionSlot(name);
    }
}
