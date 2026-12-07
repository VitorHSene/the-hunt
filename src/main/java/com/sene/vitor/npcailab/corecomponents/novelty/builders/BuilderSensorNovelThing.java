package com.sene.vitor.npcailab.corecomponents.novelty.builders;

import com.google.gson.JsonElement;
import com.hypixel.hytale.server.npc.asset.builder.Builder;
import com.hypixel.hytale.server.npc.asset.builder.BuilderDescriptorState;
import com.hypixel.hytale.server.npc.asset.builder.BuilderSupport;
import com.hypixel.hytale.server.npc.asset.builder.Feature;
import com.hypixel.hytale.server.npc.asset.builder.holder.DoubleHolder;
import com.hypixel.hytale.server.npc.asset.builder.holder.StringHolder;
import com.hypixel.hytale.server.npc.asset.builder.validators.DoubleSingleValidator;
import com.hypixel.hytale.server.npc.asset.builder.validators.StringNotEmptyValidator;
import com.hypixel.hytale.server.npc.corecomponents.builders.BuilderSensorBase;
import com.hypixel.hytale.server.npc.instructions.Sensor;
import com.sene.vitor.npcailab.corecomponents.novelty.SensorNovelThing;

import javax.annotation.Nonnull;

public class BuilderSensorNovelThing extends BuilderSensorBase {

    public static final String TYPE = "NovelThing";

    private final StringHolder phase = new StringHolder();
    private final DoubleHolder range = new DoubleHolder();
    private final DoubleHolder circleTime = new DoubleHolder();
    private final DoubleHolder orbitRadius = new DoubleHolder();
    private final DoubleHolder orbitStepDegrees = new DoubleHolder();
    private final DoubleHolder fearDistance = new DoubleHolder();
    private final DoubleHolder inspectTime = new DoubleHolder();
    private final DoubleHolder noveltySeconds = new DoubleHolder();

    @Nonnull
    @Override
    public String getShortDescription() {
        return "Something players recently put in this NPC's territory";
    }

    @Nonnull
    @Override
    public String getLongDescription() {
        return "Neophobia. Phase Fear: a place away from a fearful new block (fire). Phase Circle: a point on a circle "
                + "around a new block for CircleTime seconds after first noticing it. Phase Inspect: the block itself "
                + "until the NPC stood next to it for InspectTime seconds; then it is known and ignored.";
    }

    @Nonnull
    @Override
    public Sensor build(@Nonnull BuilderSupport builderSupport) {
        return new SensorNovelThing(this, builderSupport);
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
        requireString(data, "Phase", phase, StringNotEmptyValidator.get(), s, "Fear, Circle or Inspect", null);
        getDouble(data, "Range", range, 16, DoubleSingleValidator.greater0(), s, "How far new things are noticed",
                null);
        getDouble(data, "CircleTime", circleTime, 8, DoubleSingleValidator.greaterEqual0(), s,
                "Seconds spent circling before inspecting", null);
        getDouble(data, "OrbitRadius", orbitRadius, 6, DoubleSingleValidator.greater0(), s,
                "Distance kept while circling", null);
        getDouble(data, "OrbitStepDegrees", orbitStepDegrees, 35, DoubleSingleValidator.greater0(), s,
                "How far ahead on the circle it heads; bigger circles faster", null);
        getDouble(data, "FearDistance", fearDistance, 10, DoubleSingleValidator.greater0(), s,
                "Distance kept from fearful things", null);
        getDouble(data, "InspectTime", inspectTime, 2.5, DoubleSingleValidator.greaterEqual0(), s,
                "Seconds next to the thing before it is known", null);
        getDouble(data, "NoveltySeconds", noveltySeconds, 300, DoubleSingleValidator.greater0(), s,
                "How long a placed block counts as new", null);
        provideFeature(Feature.Position);
        return this;
    }

    public String getPhase(@Nonnull BuilderSupport support) { return phase.get(support.getExecutionContext()); }
    public double getRange(@Nonnull BuilderSupport support) { return range.get(support.getExecutionContext()); }
    public double getCircleTime(@Nonnull BuilderSupport support) { return circleTime.get(support.getExecutionContext()); }
    public double getOrbitRadius(@Nonnull BuilderSupport support) { return orbitRadius.get(support.getExecutionContext()); }
    public double getOrbitStepDegrees(@Nonnull BuilderSupport support) { return orbitStepDegrees.get(support.getExecutionContext()); }
    public double getFearDistance(@Nonnull BuilderSupport support) { return fearDistance.get(support.getExecutionContext()); }
    public double getInspectTime(@Nonnull BuilderSupport support) { return inspectTime.get(support.getExecutionContext()); }
    public double getNoveltySeconds(@Nonnull BuilderSupport support) { return noveltySeconds.get(support.getExecutionContext()); }
}
