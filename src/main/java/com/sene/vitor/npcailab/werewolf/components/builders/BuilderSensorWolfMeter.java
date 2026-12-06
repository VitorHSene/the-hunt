package com.sene.vitor.npcailab.werewolf.components.builders;

import com.google.gson.JsonElement;
import com.hypixel.hytale.server.npc.asset.builder.Builder;
import com.hypixel.hytale.server.npc.asset.builder.BuilderDescriptorState;
import com.hypixel.hytale.server.npc.asset.builder.BuilderSupport;
import com.hypixel.hytale.server.npc.asset.builder.holder.DoubleHolder;
import com.hypixel.hytale.server.npc.asset.builder.holder.StringHolder;
import com.hypixel.hytale.server.npc.asset.builder.validators.DoubleSingleValidator;
import com.hypixel.hytale.server.npc.asset.builder.validators.StringNotEmptyValidator;
import com.hypixel.hytale.server.npc.corecomponents.builders.BuilderSensorBase;
import com.hypixel.hytale.server.npc.instructions.Sensor;
import com.sene.vitor.npcailab.werewolf.components.SensorWolfMeter;

import javax.annotation.Nonnull;

public class BuilderSensorWolfMeter extends BuilderSensorBase {

    public static final String TYPE = "WolfMeter";

    private final StringHolder meter = new StringHolder();
    private final DoubleHolder min = new DoubleHolder(), max = new DoubleHolder();

    @Nonnull @Override public String getShortDescription() { return "A detection meter is within [Min, Max)"; }

    @Nonnull @Override public String getLongDescription() { return "Reads a meter the WolfMeter action fills. Provides no position: pair it with Target in an And."; }

    @Nonnull @Override public BuilderDescriptorState getBuilderDescriptorState() { return BuilderDescriptorState.Experimental; }

    @Nonnull @Override public Sensor build(@Nonnull BuilderSupport support) { return new SensorWolfMeter(this, support); }

    @Nonnull
    @Override
    public Builder<Sensor> readConfig(@Nonnull JsonElement data) {
        BuilderDescriptorState x = BuilderDescriptorState.Experimental;
        requireString(data, "Meter", meter, StringNotEmptyValidator.get(), x, "Meter name", null);
        getDouble(data, "Min", min, 0.5, DoubleSingleValidator.greaterEqual0(), x, "Matches at or above this", null);
        getDouble(data, "Max", max, 2, DoubleSingleValidator.greaterEqual0(), x, "And below this", null);
        return this;
    }

    public String getMeter(BuilderSupport s) { return meter.get(s.getExecutionContext()); }
    public double getMin(BuilderSupport s) { return min.get(s.getExecutionContext()); }
    public double getMax(BuilderSupport s) { return max.get(s.getExecutionContext()); }
}
