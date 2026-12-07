package com.sene.vitor.npcailab.werewolf.components.builders;

import com.google.gson.JsonElement;
import com.hypixel.hytale.server.npc.asset.builder.Builder;
import com.hypixel.hytale.server.npc.asset.builder.BuilderDescriptorState;
import com.hypixel.hytale.server.npc.asset.builder.BuilderSupport;
import com.hypixel.hytale.server.npc.asset.builder.holder.DoubleHolder;
import com.hypixel.hytale.server.npc.asset.builder.validators.DoubleRangeValidator;
import com.hypixel.hytale.server.npc.corecomponents.builders.BuilderActionBase;
import com.hypixel.hytale.server.npc.instructions.Action;
import com.sene.vitor.npcailab.werewolf.components.ActionWolfMarkSearched;

import javax.annotation.Nonnull;

public class BuilderActionWolfMarkSearched extends BuilderActionBase {

    public static final String TYPE = "WolfMarkSearched";

    private final DoubleHolder findChance = new DoubleHolder();

    @Nonnull @Override public String getShortDescription() { return "Remember the current search target as searched now"; }

    @Nonnull @Override public String getLongDescription() {
        return "Marks the room or hiding spot WolfSearchTarget picked as searched now. For a hiding spot the player "
                + "is in, finds them with chance FindChance.";
    }

    @Nonnull @Override public BuilderDescriptorState getBuilderDescriptorState() { return BuilderDescriptorState.Experimental; }

    @Nonnull @Override public Action build(@Nonnull BuilderSupport support) { return new ActionWolfMarkSearched(this, support); }

    @Nonnull
    @Override
    public Builder<Action> readConfig(@Nonnull JsonElement data) {
        getDouble(data, "FindChance", findChance, 0.85, DoubleRangeValidator.between01(),
                BuilderDescriptorState.Experimental,
                "Chance to find a player hiding in the opened spot", null);
        return this;
    }

    public double getFindChance(BuilderSupport s) { return findChance.get(s.getExecutionContext()); }
}
