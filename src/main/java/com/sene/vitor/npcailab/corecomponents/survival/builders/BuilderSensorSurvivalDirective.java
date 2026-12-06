package com.sene.vitor.npcailab.corecomponents.survival.builders;

import com.google.gson.JsonElement;
import com.hypixel.hytale.server.npc.asset.builder.Builder;
import com.hypixel.hytale.server.npc.asset.builder.BuilderDescriptorState;
import com.hypixel.hytale.server.npc.asset.builder.BuilderSupport;
import com.hypixel.hytale.server.npc.asset.builder.Feature;
import com.hypixel.hytale.server.npc.asset.builder.holder.StringHolder;
import com.hypixel.hytale.server.npc.asset.builder.validators.StringNotEmptyValidator;
import com.hypixel.hytale.server.npc.corecomponents.builders.BuilderSensorBase;
import com.hypixel.hytale.server.npc.instructions.Sensor;
import com.sene.vitor.npcailab.corecomponents.survival.SensorSurvivalDirective;

import javax.annotation.Nonnull;

public class BuilderSensorSurvivalDirective extends BuilderSensorBase {

    public static final String TYPE = "SurvivalDirective";

    private final StringHolder mode = new StringHolder();

    @Nonnull
    @Override
    public String getShortDescription() {
        return "What the survival mode brain wants this NPC to do";
    }

    @Nonnull
    @Override
    public String getLongDescription() {
        return "Matches while the survival brain gives this NPC a directive of the given Mode (Any, Roam, Investigate, Track, "
                + "Stalk, Chase, Pursue, Search, CheckHide, Fear, Circle). Provides the directive's position; Chase provides "
                + "the player entity, so SetMarkedTarget can lock it.";
    }

    @Nonnull
    @Override
    public Sensor build(@Nonnull BuilderSupport builderSupport) {
        return new SensorSurvivalDirective(this, builderSupport);
    }

    @Nonnull
    @Override
    public BuilderDescriptorState getBuilderDescriptorState() {
        return BuilderDescriptorState.Experimental;
    }

    @Nonnull
    @Override
    public Builder<Sensor> readConfig(@Nonnull JsonElement data) {
        getString(data, "Mode", mode, "Any", StringNotEmptyValidator.get(), BuilderDescriptorState.Experimental,
                "Directive mode to match, or Any", null);
        provideFeature(Feature.Position);
        provideFeature(Feature.LiveEntity);
        return this;
    }

    public String getMode(@Nonnull BuilderSupport support) {
        return mode.get(support.getExecutionContext());
    }
}
