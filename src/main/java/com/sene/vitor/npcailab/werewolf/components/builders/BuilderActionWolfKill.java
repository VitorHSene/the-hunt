package com.sene.vitor.npcailab.werewolf.components.builders;

import com.google.gson.JsonElement;
import com.hypixel.hytale.server.npc.asset.builder.Builder;
import com.hypixel.hytale.server.npc.asset.builder.BuilderDescriptorState;
import com.hypixel.hytale.server.npc.asset.builder.BuilderSupport;
import com.hypixel.hytale.server.npc.asset.builder.holder.StringHolder;
import com.hypixel.hytale.server.npc.asset.builder.validators.StringNotEmptyValidator;
import com.hypixel.hytale.server.npc.corecomponents.builders.BuilderActionBase;
import com.hypixel.hytale.server.npc.instructions.Action;
import com.sene.vitor.npcailab.werewolf.components.ActionWolfKill;

import javax.annotation.Nonnull;

public class BuilderActionWolfKill extends BuilderActionBase {

    public static final String TYPE = "WolfKill";

    private final StringHolder zone = new StringHolder();

    @Nonnull @Override public String getShortDescription() { return "Remember the kill: the zone that saw the target, its distance and the time"; }

    @Nonnull @Override public String getLongDescription() { return getShortDescription() + ". WolfCatch logs it with the time to the catch."; }

    @Nonnull @Override public BuilderDescriptorState getBuilderDescriptorState() { return BuilderDescriptorState.Experimental; }

    @Nonnull @Override public Action build(@Nonnull BuilderSupport support) { return new ActionWolfKill(this, support); }

    @Nonnull
    @Override
    public Builder<Action> readConfig(@Nonnull JsonElement data) {
        requireString(data, "Zone", zone, StringNotEmptyValidator.get(), BuilderDescriptorState.Experimental,
                "The zone that saw the target (for the log)", null);
        return this;
    }

    public String getZone(BuilderSupport s) { return zone.get(s.getExecutionContext()); }
}
