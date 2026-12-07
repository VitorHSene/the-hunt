package com.sene.vitor.npcailab.werewolf.components.builders;

import com.google.gson.JsonElement;
import com.hypixel.hytale.server.npc.asset.builder.Builder;
import com.hypixel.hytale.server.npc.asset.builder.BuilderDescriptorState;
import com.hypixel.hytale.server.npc.asset.builder.BuilderSupport;
import com.hypixel.hytale.server.npc.corecomponents.IEntityFilter;
import com.hypixel.hytale.server.npc.corecomponents.builders.BuilderEntityFilterBase;
import com.sene.vitor.npcailab.werewolf.components.EntityFilterWolfHidden;

import javax.annotation.Nonnull;
import java.util.List;

public class BuilderEntityFilterWolfHidden extends BuilderEntityFilterBase {

    private String[] kinds = {};

    public static final String TYPE = "WolfHidden";

    @Nonnull @Override public String getShortDescription() { return "Matches a player hiding in a survival hiding spot"; }

    @Nonnull @Override public String getLongDescription() { return getShortDescription() + " (or the Werewolf_Test_Prey_Hidden test NPC)."; }

    @Nonnull @Override public IEntityFilter build(BuilderSupport support) { return new EntityFilterWolfHidden(List.of(kinds)); }

    @Nonnull @Override public BuilderDescriptorState getBuilderDescriptorState() { return BuilderDescriptorState.Experimental; }

    @Nonnull @Override public Builder<IEntityFilter> readConfig(JsonElement data) {
        getStringArray(data, "Kinds", v -> kinds = v, null, kinds, null, BuilderDescriptorState.Experimental,
                "Only these hiding spot kinds count (wardrobe, bed, table, crawl, chest); empty means all", null);
        return this;
    }
}
