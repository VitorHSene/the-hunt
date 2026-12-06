package com.sene.vitor.npcailab.werewolf.components.builders;

import com.google.gson.JsonElement;
import com.hypixel.hytale.server.npc.asset.builder.Builder;
import com.hypixel.hytale.server.npc.asset.builder.BuilderDescriptorState;
import com.hypixel.hytale.server.npc.asset.builder.BuilderSupport;
import com.hypixel.hytale.server.npc.corecomponents.builders.BuilderActionBase;
import com.hypixel.hytale.server.npc.instructions.Action;
import com.sene.vitor.npcailab.werewolf.components.ActionWolfCatch;

import javax.annotation.Nonnull;

public class BuilderActionWolfCatch extends BuilderActionBase {

    public static final String TYPE = "WolfCatch";

    @Nonnull @Override public String getShortDescription() { return "Catch the player: the survival match ends as CAUGHT"; }

    @Nonnull @Override public String getLongDescription() { return getShortDescription() + ". Gate it with WolfReach; play the attack animation before it."; }

    @Nonnull @Override public BuilderDescriptorState getBuilderDescriptorState() { return BuilderDescriptorState.Experimental; }

    @Nonnull @Override public Action build(@Nonnull BuilderSupport support) { return new ActionWolfCatch(this); }

    @Nonnull
    @Override
    public Builder<Action> readConfig(@Nonnull JsonElement data) {
        return this;
    }
}
