package com.sene.vitor.npcailab.werewolf.components.builders;

import com.google.gson.JsonElement;
import com.hypixel.hytale.server.npc.asset.builder.Builder;
import com.hypixel.hytale.server.npc.asset.builder.BuilderDescriptorState;
import com.hypixel.hytale.server.npc.asset.builder.BuilderSupport;
import com.hypixel.hytale.server.npc.asset.builder.Feature;
import com.hypixel.hytale.server.npc.asset.builder.holder.DoubleHolder;
import com.hypixel.hytale.server.npc.asset.builder.holder.IntHolder;
import com.hypixel.hytale.server.npc.asset.builder.holder.StringHolder;
import com.hypixel.hytale.server.npc.asset.builder.validators.DoubleRangeValidator;
import com.hypixel.hytale.server.npc.asset.builder.validators.DoubleSingleValidator;
import com.hypixel.hytale.server.npc.asset.builder.validators.IntSingleValidator;
import com.hypixel.hytale.server.npc.asset.builder.validators.StringNotEmptyValidator;
import com.hypixel.hytale.server.npc.corecomponents.builders.BuilderSensorBase;
import com.hypixel.hytale.server.npc.instructions.Sensor;
import com.sene.vitor.npcailab.werewolf.components.SensorWolfSearchTarget;

import javax.annotation.Nonnull;

public class BuilderSensorWolfSearchTarget extends BuilderSensorBase {

    private final StringHolder centerSlot = new StringHolder();

    public int getCenterSlot(BuilderSupport s) {
        String name = centerSlot.get(s.getExecutionContext());
        return name == null || name.isEmpty() ? -1 : s.getPositionSlot(name);
    }

    public static final String TYPE = "WolfSearchTarget";

    private final StringHolder kind = new StringHolder();
    private final DoubleHolder revisit = new DoubleHolder(), radius = new DoubleHolder(), recheck = new DoubleHolder();
    private final IntHolder choices = new IntHolder(), minRoomCells = new IntHolder();

    @Nonnull @Override public String getShortDescription() { return "The next room or hiding spot to search, from the wolf's memory"; }

    @Nonnull @Override public String getLongDescription() {
        return "Kind Room: a reachable room not searched for RevisitSeconds, one of the Choices nearest. Kind HideSpot: the nearest reachable "
                + "hiding spot within Radius not opened for RevisitSeconds. Recheck: chance a recently searched place counts as new. "
                + "Kind Sweep: Choices points along the walls of the area around CenterSlot, walked one by one. "
                + "Keeps its pick until WolfMarkSearched. Provides where to stand.";
    }

    @Nonnull @Override public BuilderDescriptorState getBuilderDescriptorState() { return BuilderDescriptorState.Experimental; }

    @Nonnull @Override public Sensor build(@Nonnull BuilderSupport support) { return new SensorWolfSearchTarget(this, support); }

    @Nonnull
    @Override
    public Builder<Sensor> readConfig(@Nonnull JsonElement data) {
        BuilderDescriptorState x = BuilderDescriptorState.Experimental;
        getString(data, "Kind", kind, "Room", StringNotEmptyValidator.get(), x, "Room, HideSpot or Sweep", null);
        getDouble(data, "RevisitSeconds", revisit, 90, DoubleSingleValidator.greaterEqual0(), x,
                "Seconds before a searched place is worth searching again", null);
        getDouble(data, "Radius", radius, 10, DoubleSingleValidator.greater0(), x,
                "HideSpot: how far from the wolf a spot may be", null);
        getDouble(data, "Recheck", recheck, 0.1, DoubleRangeValidator.between01(), x,
                "Chance a recently searched place counts as new", null);
        getInt(data, "Choices", choices, 4, IntSingleValidator.greater0(), x,
                "Room: pick at random among this many nearest", null);
        getString(data, "CenterSlot", centerSlot, null, null, x,
                "HideSpot: measure Radius from the position in this slot (where it lost the player) instead of from the wolf", null);
        getInt(data, "MinRoomCells", minRoomCells, 12, IntSingleValidator.greater0(), x,
                "Room: skip rooms smaller than this", null);
        provideFeature(Feature.Position);
        return this;
    }

    public String getKind(BuilderSupport s) { return kind.get(s.getExecutionContext()); }
    public double getRevisitSeconds(BuilderSupport s) { return revisit.get(s.getExecutionContext()); }
    public double getRadius(BuilderSupport s) { return radius.get(s.getExecutionContext()); }
    public double getRecheck(BuilderSupport s) { return recheck.get(s.getExecutionContext()); }
    public int getChoices(BuilderSupport s) { return choices.get(s.getExecutionContext()); }
    public int getMinRoomCells(BuilderSupport s) { return minRoomCells.get(s.getExecutionContext()); }
}
