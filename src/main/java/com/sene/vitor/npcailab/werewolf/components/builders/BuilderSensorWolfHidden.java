package com.sene.vitor.npcailab.werewolf.components.builders;

import com.google.gson.JsonElement;
import com.hypixel.hytale.server.npc.asset.builder.Builder;
import com.hypixel.hytale.server.npc.asset.builder.BuilderDescriptorState;
import com.hypixel.hytale.server.npc.asset.builder.BuilderSupport;
import com.hypixel.hytale.server.npc.asset.builder.Feature;
import com.hypixel.hytale.server.npc.asset.builder.holder.DoubleHolder;
import com.hypixel.hytale.server.npc.asset.builder.validators.DoubleRangeValidator;
import com.hypixel.hytale.server.npc.asset.builder.validators.DoubleSingleValidator;
import com.hypixel.hytale.server.npc.corecomponents.builders.BuilderSensorBase;
import com.hypixel.hytale.server.npc.instructions.Sensor;
import com.sene.vitor.npcailab.werewolf.components.SensorWolfHidden;

import javax.annotation.Nonnull;

public class BuilderSensorWolfHidden extends BuilderSensorBase {

    public static final String TYPE = "WolfHidden";

    private final DoubleHolder range = new DoubleHolder(), angle = new DoubleHolder(), fillExposed = new DoubleHolder(),
            fillCovered = new DoubleHolder(), minMeter = new DoubleHolder();
    private String[] exposedKinds = {"bed", "table"};

    @Nonnull @Override public String getShortDescription() { return "A hidden player the wolf has found"; }

    @Nonnull @Override public String getLongDescription() {
        return "Matches when the match player is hiding and either a search opened that exact spot (WolfMarkSearched) or the spot stayed "
                + "in front of the wolf (within Range and Angle) until a meter reached MinMeter. Provides the player.";
    }

    @Nonnull @Override public BuilderDescriptorState getBuilderDescriptorState() { return BuilderDescriptorState.Experimental; }

    @Nonnull @Override public Sensor build(@Nonnull BuilderSupport support) { return new SensorWolfHidden(this, support); }

    @Nonnull
    @Override
    public Builder<Sensor> readConfig(@Nonnull JsonElement data) {
        BuilderDescriptorState x = BuilderDescriptorState.Experimental;
        getDouble(data, "Range", range, 5, DoubleSingleValidator.greater0(), x, "How close the hiding spot must be",
                null);
        getDouble(data, "Angle", angle, 50, DoubleRangeValidator.between(0, 360), x,
                "Cone in front of the head the spot must be in, degrees", null);
        getDouble(data, "FillExposed", fillExposed, 0.7, DoubleSingleValidator.greaterEqual0(), x,
                "Meter per second for an exposed kind", null);
        getDouble(data, "FillCovered", fillCovered, 0.08, DoubleSingleValidator.greaterEqual0(), x,
                "Meter per second for the other kinds; also the drain", null);
        getDouble(data, "MinMeter", minMeter, 1, DoubleRangeValidator.between01(), x,
                "Meter at which the player is found", null);
        getStringArray(data, "ExposedKinds", v -> exposedKinds = v, null, exposedKinds, null, x,
                "Hiding spot kinds that hide badly (wardrobe, bed, table, crawl, chest)", null);
        provideFeature(Feature.LiveEntity);
        return this;
    }

    public double getRange(BuilderSupport s) { return range.get(s.getExecutionContext()); }
    public double getAngle(BuilderSupport s) { return angle.get(s.getExecutionContext()); }
    public double getFillExposed(BuilderSupport s) { return fillExposed.get(s.getExecutionContext()); }
    public double getFillCovered(BuilderSupport s) { return fillCovered.get(s.getExecutionContext()); }
    public double getMinMeter(BuilderSupport s) { return minMeter.get(s.getExecutionContext()); }
    public String[] getExposedKinds(BuilderSupport s) { return exposedKinds; }
}
