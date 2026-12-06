package com.sene.vitor.npcailab.werewolf.components.builders;

import com.google.gson.JsonElement;
import com.hypixel.hytale.server.npc.asset.builder.Builder;
import com.hypixel.hytale.server.npc.asset.builder.BuilderDescriptorState;
import com.hypixel.hytale.server.npc.asset.builder.BuilderSupport;
import com.hypixel.hytale.server.npc.corecomponents.IEntityFilter;
import com.hypixel.hytale.server.npc.corecomponents.builders.BuilderEntityFilterBase;
import com.sene.vitor.npcailab.werewolf.components.EntityFilterWolfHidden;

import javax.annotation.Nonnull;

public class BuilderEntityFilterWolfHidden extends BuilderEntityFilterBase {

    public static final String TYPE = "WolfHidden";

    @Nonnull @Override public String getShortDescription() { return "Matches a player hiding in a survival hiding spot"; }

    @Nonnull @Override public String getLongDescription() { return getShortDescription() + " (or the Werewolf_Test_Prey_Hidden test NPC)."; }

    @Nonnull @Override public IEntityFilter build(BuilderSupport support) { return new EntityFilterWolfHidden(); }

    @Nonnull @Override public BuilderDescriptorState getBuilderDescriptorState() { return BuilderDescriptorState.Experimental; }

    @Nonnull @Override public Builder<IEntityFilter> readConfig(JsonElement data) { return this; }
}
