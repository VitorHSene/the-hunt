package com.sene.vitor.npcailab.werewolf.components.builders;

import com.google.gson.JsonElement;
import com.hypixel.hytale.server.npc.asset.builder.Builder;
import com.hypixel.hytale.server.npc.asset.builder.BuilderDescriptorState;
import com.hypixel.hytale.server.npc.asset.builder.BuilderSupport;
import com.hypixel.hytale.server.npc.asset.builder.Feature;
import com.hypixel.hytale.server.npc.asset.builder.holder.BooleanHolder;
import com.hypixel.hytale.server.npc.asset.builder.holder.DoubleHolder;
import com.hypixel.hytale.server.npc.asset.builder.holder.StringHolder;
import com.hypixel.hytale.server.npc.asset.builder.validators.DoubleRangeValidator;
import com.hypixel.hytale.server.npc.asset.builder.validators.DoubleSingleValidator;
import com.hypixel.hytale.server.npc.asset.builder.validators.StringNotEmptyValidator;
import com.hypixel.hytale.server.npc.corecomponents.builders.BuilderSensorBase;
import com.hypixel.hytale.server.npc.instructions.Sensor;
import com.sene.vitor.npcailab.werewolf.components.SensorWolfSight;

import javax.annotation.Nonnull;

public class BuilderSensorWolfSight extends BuilderSensorBase {

    public static final String TYPE = "WolfSight";

    public record Cones(double focusedAngle, double focusedRange, double focusedFill,
                        double mainAngle, double mainRange, double mainFill,
                        double peripheralAngle, double peripheralRange, double peripheralFill,
                        double drain, double darkVisibility, double torchVisibility, double crouchMultiplier,
                        boolean engineLineOfSight, boolean doorsBlockSight) {}

    private final StringHolder cone = new StringHolder();
    private final BooleanHolder updatesMeters = new BooleanHolder();
    private final StringHolder lineOfSight = new StringHolder();
    private final BooleanHolder doorsBlockSight = new BooleanHolder();
    private final DoubleHolder minMeter = new DoubleHolder();
    private final DoubleHolder focusedAngle = new DoubleHolder(), focusedRange = new DoubleHolder(), focusedFill = new DoubleHolder();
    private final DoubleHolder mainAngle = new DoubleHolder(), mainRange = new DoubleHolder(), mainFill = new DoubleHolder();
    private final DoubleHolder peripheralAngle = new DoubleHolder(), peripheralRange = new DoubleHolder(), peripheralFill = new DoubleHolder();
    private final DoubleHolder drain = new DoubleHolder(), darkVisibility = new DoubleHolder(), torchVisibility = new DoubleHolder(),
            crouchMultiplier = new DoubleHolder();

    @Nonnull @Override public String getShortDescription() { return "Three view cones with detection meters"; }

    @Nonnull @Override public String getLongDescription() {
        return "Focused, main and peripheral cones in front of the head. Each has a meter 0..1 that fills while the player is in it "
                + "and in line of sight (slower far away, in the dark, crouched; faster with a torch) and drains otherwise. "
                + "Matches when Cone's meter >= MinMeter and provides the player.";
    }

    @Nonnull @Override public BuilderDescriptorState getBuilderDescriptorState() { return BuilderDescriptorState.Experimental; }

    @Nonnull @Override public Sensor build(@Nonnull BuilderSupport support) { return new SensorWolfSight(this, support); }

    @Nonnull
    @Override
    public Builder<Sensor> readConfig(@Nonnull JsonElement data) {
        BuilderDescriptorState x = BuilderDescriptorState.Experimental;
        getBoolean(data, "UpdatesMeters", updatesMeters, false, x,
                "This one moves the meters each tick with its cone fields (exactly one per role)", null);
        getString(data, "Cone", cone, "Any", StringNotEmptyValidator.get(), x,
                "Focused, Main, Peripheral or Any (the fullest meter)", null);
        getDouble(data, "MinMeter", minMeter, 0.5, DoubleRangeValidator.between01(), x,
                "Meter level at which it matches", null);
        getDouble(data, "FocusedAngle", focusedAngle, 30, DoubleRangeValidator.between(0, 360), x,
                "Focused cone width, degrees", null);
        getDouble(data, "FocusedRange", focusedRange, 12, DoubleSingleValidator.greaterEqual0(), x,
                "Focused cone reach, blocks", null);
        getDouble(data, "FocusedFill", focusedFill, 5, DoubleSingleValidator.greaterEqual0(), x,
                "Focused meter per second at full visibility", null);
        getDouble(data, "MainAngle", mainAngle, 100, DoubleRangeValidator.between(0, 360), x,
                "Main cone width, degrees", null);
        getDouble(data, "MainRange", mainRange, 24, DoubleSingleValidator.greaterEqual0(), x,
                "Main cone reach, blocks", null);
        getDouble(data, "MainFill", mainFill, 0.8, DoubleSingleValidator.greaterEqual0(), x,
                "Main meter per second at full visibility", null);
        getDouble(data, "PeripheralAngle", peripheralAngle, 200, DoubleRangeValidator.between(0, 360), x,
                "Peripheral cone width, degrees", null);
        getDouble(data, "PeripheralRange", peripheralRange, 14, DoubleSingleValidator.greaterEqual0(), x,
                "Peripheral cone reach, blocks", null);
        getDouble(data, "PeripheralFill", peripheralFill, 0.6, DoubleSingleValidator.greaterEqual0(), x,
                "Peripheral meter per second at full visibility", null);
        getDouble(data, "Drain", drain, 0.25, DoubleSingleValidator.greaterEqual0(), x,
                "Meter lost per second while not seen", null);
        getDouble(data, "DarkVisibility", darkVisibility, 0.25, DoubleRangeValidator.between01(), x,
                "Visibility in full darkness (1 = light makes no difference)", null);
        getDouble(data, "TorchVisibility", torchVisibility, 1, DoubleRangeValidator.between01(), x,
                "Visibility of a player holding a lit torch, at least", null);
        getString(data, "LineOfSight", lineOfSight, "Grid", StringNotEmptyValidator.get(), x,
                "Grid: a ray through the wolf nav's block snapshot (works where chunk sections are unloaded). "
                        + "Engine: the NPC position cache's ray", null);
        getBoolean(data, "DoorsBlockSight", doorsBlockSight, true, x, "Grid line of sight: doors block the view", null);
        getDouble(data, "CrouchMultiplier", crouchMultiplier, 0.6, DoubleRangeValidator.between01(), x,
                "Visibility multiplier for a crouching player", null);
        provideFeature(Feature.LiveEntity);
        return this;
    }

    public String getCone(BuilderSupport s) { return cone.get(s.getExecutionContext()); }
    public double getMinMeter(BuilderSupport s) { return minMeter.get(s.getExecutionContext()); }
    public boolean isUpdatesMeters(BuilderSupport s) { return updatesMeters.get(s.getExecutionContext()); }

    public Cones cones(BuilderSupport s) {
        var c = s.getExecutionContext();
        return new Cones(focusedAngle.get(c), focusedRange.get(c), focusedFill.get(c), mainAngle.get(c),
                mainRange.get(c), mainFill.get(c),
                peripheralAngle.get(c), peripheralRange.get(c), peripheralFill.get(c), drain.get(c), darkVisibility.get(c),
                torchVisibility.get(c), crouchMultiplier.get(c), "Engine".equalsIgnoreCase(lineOfSight.get(c)), doorsBlockSight.get(c));
    }
}
