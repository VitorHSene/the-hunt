package com.sene.vitor.npcailab.corecomponents.hunt.builders;

import com.sene.vitor.npcailab.corecomponents.hunt.HuntScore;
import com.sene.vitor.npcailab.corecomponents.hunt.SensorHuntScore;

import com.google.gson.JsonElement;
import com.hypixel.hytale.server.npc.asset.builder.Builder;
import com.hypixel.hytale.server.npc.asset.builder.BuilderDescriptorState;
import com.hypixel.hytale.server.npc.asset.builder.BuilderSupport;
import com.hypixel.hytale.server.npc.asset.builder.Feature;
import com.hypixel.hytale.server.npc.asset.builder.holder.BooleanHolder;
import com.hypixel.hytale.server.npc.asset.builder.holder.DoubleHolder;
import com.hypixel.hytale.server.npc.asset.builder.holder.StringHolder;
import com.hypixel.hytale.server.npc.asset.builder.validators.DoubleSingleValidator;
import com.hypixel.hytale.server.npc.asset.builder.validators.StringNotEmptyValidator;
import com.hypixel.hytale.server.npc.corecomponents.builders.BuilderSensorBase;
import com.hypixel.hytale.server.npc.instructions.Sensor;

import javax.annotation.Nonnull;

public class BuilderSensorHuntScore extends BuilderSensorBase {

    public static final String TYPE = "HuntScore";

    private final StringHolder targetSlot = new StringHolder();
    private final DoubleHolder minScore = new DoubleHolder();
    private final DoubleHolder maxScore = new DoubleHolder();
    private final DoubleHolder packRange = new DoubleHolder();
    private final DoubleHolder allyRange = new DoubleHolder();
    private final DoubleHolder targetViewAngle = new DoubleHolder();
    private final DoubleHolder wFacingAway = new DoubleHolder();
    private final DoubleHolder wHurt = new DoubleHolder();
    private final DoubleHolder wPack = new DoubleHolder();
    private final DoubleHolder wAlone = new DoubleHolder();
    private final DoubleHolder wFleeing = new DoubleHolder();
    private final DoubleHolder wStandsGround = new DoubleHolder();
    private final StringHolder targetFacing = new StringHolder();
    private final StringHolder approach = new StringHolder();
    private final DoubleHolder minPackmates = new DoubleHolder();
    private final DoubleHolder slotRadius = new DoubleHolder();
    private final DoubleHolder flankTime = new DoubleHolder();
    private final BooleanHolder debug = new BooleanHolder();

    @Nonnull
    @Override
    public String getShortDescription() {
        return "Rates the target as prey (0..1) and matches inside a score band";
    }

    @Nonnull
    @Override
    public String getLongDescription() {
        return "Utility rating of the target in TargetSlot from weighted factors: target facing away, target hurt, "
                + "packmates (same role) nearby, target alone, target moving away, target standing its ground (against). "
                + "Matches when the rating is within [MinScore, MaxScore]; provides the target position.";
    }

    @Nonnull
    @Override
    public Sensor build(@Nonnull BuilderSupport builderSupport) {
        return new SensorHuntScore(this, builderSupport);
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
        getString(data, "TargetSlot", targetSlot, "LockedTarget", StringNotEmptyValidator.get(), s,
                "Marked target to rate", null);
        getDouble(data, "MinScore", minScore, 0, DoubleSingleValidator.greaterEqual0(), s,
                "Lowest rating that matches", null);
        getDouble(data, "MaxScore", maxScore, 1, DoubleSingleValidator.greaterEqual0(), s,
                "Highest rating that matches", null);
        getDouble(data, "PackRange", packRange, 12, DoubleSingleValidator.greater0(), s,
                "Packmates counted within this range", null);
        getDouble(data, "AllyRange", allyRange, 8, DoubleSingleValidator.greater0(), s,
                "Target's allies counted within this range", null);
        getDouble(data, "TargetViewAngle", targetViewAngle, 100, DoubleSingleValidator.greater0(), s,
                "Degrees the target sees in front of it", null);
        getDouble(data, "WeightFacingAway", wFacingAway, 1, DoubleSingleValidator.greaterEqual0(), s,
                "Target is not looking at this NPC", null);
        getDouble(data, "WeightHurt", wHurt, 1, DoubleSingleValidator.greaterEqual0(), s, "Target is missing health",
                null);
        getDouble(data, "WeightPack", wPack, 1, DoubleSingleValidator.greaterEqual0(), s,
                "Packmates nearby (3 or more counts full)", null);
        getDouble(data, "WeightAlone", wAlone, 0.5, DoubleSingleValidator.greaterEqual0(), s,
                "Target has no allies near it", null);
        getDouble(data, "WeightFleeing", wFleeing, 1, DoubleSingleValidator.greaterEqual0(), s,
                "Target is moving away", null);
        getDouble(data, "WeightStandsGround", wStandsGround, 1, DoubleSingleValidator.greaterEqual0(), s,
                "Target faces this NPC and holds still (counts against)", null);
        getString(data, "TargetFacing", targetFacing, "Any", StringNotEmptyValidator.get(), s,
                "Any, Away (target not looking at this NPC) or Toward", null);
        getString(data, "Approach", approach, "Direct", StringNotEmptyValidator.get(), s,
                "Direct: provides the target position. Flank: provides this NPC's place on a circle around the "
                        + "target, shared out among packmates", null);
        getDouble(data, "MinPackmates", minPackmates, 0, DoubleSingleValidator.greaterEqual0(), s,
                "Packmates (same role, within PackRange) needed to match", null);
        getDouble(data, "SlotRadius", slotRadius, 5, DoubleSingleValidator.greater0(), s,
                "Flank only: radius of the circle around the target", null);
        getDouble(data, "FlankTime", flankTime, 5, DoubleSingleValidator.greater0(), s,
                "Flank only: seconds to get into place before giving up on it", null);
        getBoolean(data, "Debug", debug, false, s, "Log the rating and its factors once a second while matching", null);
        provideFeature(Feature.Position);
        return this;
    }

    public int getTargetSlot(@Nonnull BuilderSupport support) {
        return support.getTargetSlot(targetSlot.get(support.getExecutionContext()));
    }

    public double getMinScore(@Nonnull BuilderSupport support) { return minScore.get(support.getExecutionContext()); }
    public double getMaxScore(@Nonnull BuilderSupport support) { return maxScore.get(support.getExecutionContext()); }
    public double getPackRange(@Nonnull BuilderSupport support) { return packRange.get(support.getExecutionContext()); }
    public double getAllyRange(@Nonnull BuilderSupport support) { return allyRange.get(support.getExecutionContext()); }
    public double getTargetViewAngle(@Nonnull BuilderSupport support) { return targetViewAngle.get(support.getExecutionContext()); }
    public boolean isDebug(@Nonnull BuilderSupport support) { return debug.get(support.getExecutionContext()); }
    public String getTargetFacing(@Nonnull BuilderSupport support) { return targetFacing.get(support.getExecutionContext()); }
    public String getApproach(@Nonnull BuilderSupport support) { return approach.get(support.getExecutionContext()); }
    public int getMinPackmates(@Nonnull BuilderSupport support) { return (int) Math.round(minPackmates.get(support.getExecutionContext())); }
    public double getSlotRadius(@Nonnull BuilderSupport support) { return slotRadius.get(support.getExecutionContext()); }
    public double getFlankTime(@Nonnull BuilderSupport support) { return flankTime.get(support.getExecutionContext()); }

    public HuntScore.Weights getWeights(@Nonnull BuilderSupport support) {
        var c = support.getExecutionContext();
        return new HuntScore.Weights(wFacingAway.get(c), wHurt.get(c), wPack.get(c), wAlone.get(c), wFleeing.get(c),
                wStandsGround.get(c));
    }
}
