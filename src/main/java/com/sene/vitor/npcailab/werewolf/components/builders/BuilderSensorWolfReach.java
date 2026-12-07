package com.sene.vitor.npcailab.werewolf.components.builders;

import com.google.gson.JsonElement;
import com.hypixel.hytale.server.npc.asset.builder.Builder;
import com.hypixel.hytale.server.npc.asset.builder.BuilderDescriptorState;
import com.hypixel.hytale.server.npc.asset.builder.BuilderSupport;
import com.hypixel.hytale.server.npc.asset.builder.Feature;
import com.hypixel.hytale.server.npc.asset.builder.holder.DoubleHolder;
import com.hypixel.hytale.server.npc.asset.builder.holder.StringHolder;
import com.hypixel.hytale.server.npc.asset.builder.validators.DoubleSingleValidator;
import com.hypixel.hytale.server.npc.corecomponents.builders.BuilderSensorBase;
import com.hypixel.hytale.server.npc.instructions.Sensor;
import com.sene.vitor.npcailab.werewolf.components.SensorWolfReach;

import javax.annotation.Nonnull;

public class BuilderSensorWolfReach extends BuilderSensorBase {

    public static final String TYPE = "WolfReach";

    private final DoubleHolder reach = new DoubleHolder(), within = new DoubleHolder();

    @Nonnull @Override public String getShortDescription() { return "The wolf can walk to within Reach of the player"; }

    @Nonnull @Override public String getLongDescription() {
        return "Matches when the wolf nav has a cell the wolf can walk to within Reach blocks of the player (horizontal, 2 up or down). "
                + "With Within > 0 the wolf must also be within that distance now. Provides the player.";
    }

    @Nonnull @Override public BuilderDescriptorState getBuilderDescriptorState() { return BuilderDescriptorState.Experimental; }

    @Nonnull @Override public Sensor build(@Nonnull BuilderSupport support) { return new SensorWolfReach(this, support); }

    @Nonnull
    @Override
    public Builder<Sensor> readConfig(@Nonnull JsonElement data) {
        BuilderDescriptorState x = BuilderDescriptorState.Experimental;
        getDouble(data, "Reach", reach, 2.5, DoubleSingleValidator.greater0(), x,
                "Kill reach: a walkable cell must be this close to the player", null);
        getString(data, "TargetSlot", targetSlot, "LockedTarget", null, x,
                "Whose reach: the entity in this target slot (the match player when the slot is empty)", null);
        getDouble(data, "Within", within, 0, DoubleSingleValidator.greaterEqual0(), x,
                "0, or how close the wolf must already be", null);
        provideFeature(Feature.LiveEntity);
        return this;
    }

    private final StringHolder targetSlot = new StringHolder();

    public int getTargetSlot(BuilderSupport s) { return s.getTargetSlot(targetSlot.get(s.getExecutionContext())); }
    public double getReach(BuilderSupport s) { return reach.get(s.getExecutionContext()); }
    public double getWithin(BuilderSupport s) { return within.get(s.getExecutionContext()); }
}
