package com.sene.vitor.npcailab.werewolf.components.builders;

import com.google.gson.JsonElement;
import com.hypixel.hytale.server.npc.asset.builder.Builder;
import com.hypixel.hytale.server.npc.asset.builder.BuilderDescriptorState;
import com.hypixel.hytale.server.npc.asset.builder.BuilderSupport;
import com.hypixel.hytale.server.npc.asset.builder.Feature;
import com.hypixel.hytale.server.npc.asset.builder.holder.BooleanHolder;
import com.hypixel.hytale.server.npc.asset.builder.holder.StringHolder;
import com.hypixel.hytale.server.npc.asset.builder.validators.StringNotEmptyValidator;
import com.hypixel.hytale.server.npc.corecomponents.builders.BuilderSensorBase;
import com.hypixel.hytale.server.npc.instructions.Sensor;
import com.sene.vitor.npcailab.werewolf.components.SensorWolfDirector;

import javax.annotation.Nonnull;

public class BuilderSensorWolfDirector extends BuilderSensorBase {

    public static final String TYPE = "WolfDirector";

    private final StringHolder stage = new StringHolder();
    private final BooleanHolder onlyNew = new BooleanHolder();

    @Nonnull @Override public String getShortDescription() { return "The director's search hint (front stage) or the den (back stage)"; }

    @Nonnull @Override public String getLongDescription() {
        return "Stage Front: matches with the director's latest search point near the player; with OnlyNew only once per hint. "
                + "Stage Back: matches with the den position while the director keeps the wolf back stage.";
    }

    @Nonnull @Override public BuilderDescriptorState getBuilderDescriptorState() { return BuilderDescriptorState.Experimental; }

    @Nonnull @Override public Sensor build(@Nonnull BuilderSupport support) { return new SensorWolfDirector(this, support); }

    @Nonnull
    @Override
    public Builder<Sensor> readConfig(@Nonnull JsonElement data) {
        BuilderDescriptorState x = BuilderDescriptorState.Experimental;
        getString(data, "Stage", stage, "Front", StringNotEmptyValidator.get(), x, "Front or Back", null);
        getBoolean(data, "OnlyNew", onlyNew, true, x, "Front: match once per hint", null);
        provideFeature(Feature.Position);
        return this;
    }

    public String getStage(BuilderSupport s) { return stage.get(s.getExecutionContext()); }
    public boolean isOnlyNew(BuilderSupport s) { return onlyNew.get(s.getExecutionContext()); }
}
