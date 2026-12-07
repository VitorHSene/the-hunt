package com.sene.vitor.npcailab.werewolf.components.builders;

import com.google.gson.JsonElement;
import com.hypixel.hytale.server.npc.asset.builder.Builder;
import com.hypixel.hytale.server.npc.asset.builder.BuilderDescriptorState;
import com.hypixel.hytale.server.npc.asset.builder.BuilderSupport;
import com.hypixel.hytale.server.npc.asset.builder.Feature;
import com.hypixel.hytale.server.npc.asset.builder.holder.BooleanHolder;
import com.hypixel.hytale.server.npc.asset.builder.holder.DoubleHolder;
import com.hypixel.hytale.server.npc.asset.builder.holder.IntHolder;
import com.hypixel.hytale.server.npc.asset.builder.holder.StringHolder;
import com.hypixel.hytale.server.npc.asset.builder.validators.DoubleSingleValidator;
import com.hypixel.hytale.server.npc.asset.builder.validators.IntSingleValidator;
import com.hypixel.hytale.server.npc.asset.builder.validators.StringNotEmptyValidator;
import com.hypixel.hytale.server.npc.corecomponents.builders.BuilderSensorBase;
import com.hypixel.hytale.server.npc.instructions.Sensor;
import com.sene.vitor.npcailab.werewolf.components.SensorWolfRoute;

import javax.annotation.Nonnull;

public class BuilderSensorWolfRoute extends BuilderSensorBase {

    public static final String TYPE = "WolfRoute";

    private final StringHolder slot = new StringHolder();
    private final IntHolder lookahead = new IntHolder();
    private final DoubleHolder arrive = new DoubleHolder(), waypointRadius = new DoubleHolder(), replan = new DoubleHolder(), stuck = new DoubleHolder();
    private final BooleanHolder autoCrouch = new BooleanHolder(), openDoors = new BooleanHolder();

    @Nonnull @Override public String getShortDescription() { return "Next waypoint of the wolf nav route to a stored position"; }

    @Nonnull @Override public String getLongDescription() {
        return "Plans over the wolf nav (room graph, then cells, a slice per tick) to the position in Slot and provides the next waypoint, "
                + "up to Lookahead cells ahead along level ground. Does not match once within ArriveDistance, or when there is no route.";
    }

    @Nonnull @Override public BuilderDescriptorState getBuilderDescriptorState() { return BuilderDescriptorState.Experimental; }

    @Nonnull @Override public Sensor build(@Nonnull BuilderSupport support) { return new SensorWolfRoute(this, support); }

    @Nonnull
    @Override
    public Builder<Sensor> readConfig(@Nonnull JsonElement data) {
        BuilderDescriptorState x = BuilderDescriptorState.Experimental;
        requireString(data, "Slot", slot, StringNotEmptyValidator.get(), x,
                "Position slot holding the goal (set it with StorePosition)", null);
        getInt(data, "Lookahead", lookahead, 6, IntSingleValidator.greater0(), x,
                "How many route cells ahead the waypoint may be", null);
        getDouble(data, "ArriveDistance", arrive, 1.5, DoubleSingleValidator.greater0(), x,
                "Horizontal distance to the goal that counts as arrived", null);
        getDouble(data, "WaypointRadius", waypointRadius, 0.9, DoubleSingleValidator.greater0(), x,
                "Distance at which a route cell counts as passed", null);
        getDouble(data, "ReplanDistance", replan, 2, DoubleSingleValidator.greater0(), x,
                "Plan again when the goal moves more than this", null);
        getDouble(data, "StuckSeconds", stuck, 6, DoubleSingleValidator.greater0(), x,
                "No progress along the route for this long: give the goal up (stop matching)", null);
        getBoolean(data, "AutoCrouch", autoCrouch, true, x,
                "Crouch through cells too low to stand in, stand up after", null);
        getBoolean(data, "OpenDoors", openDoors, true, x, "Open closed doors on the route a few cells ahead", null);
        provideFeature(Feature.Position);
        return this;
    }

    public int getSlot(BuilderSupport s) { return s.getPositionSlot(slot.get(s.getExecutionContext())); }
    public String getSlotName(BuilderSupport s) { return slot.get(s.getExecutionContext()); }
    public int getLookahead(BuilderSupport s) { return lookahead.get(s.getExecutionContext()); }
    public double getArriveDistance(BuilderSupport s) { return arrive.get(s.getExecutionContext()); }
    public double getWaypointRadius(BuilderSupport s) { return waypointRadius.get(s.getExecutionContext()); }
    public double getReplanDistance(BuilderSupport s) { return replan.get(s.getExecutionContext()); }
    public double getStuckSeconds(BuilderSupport s) { return stuck.get(s.getExecutionContext()); }
    public boolean isAutoCrouch(BuilderSupport s) { return autoCrouch.get(s.getExecutionContext()); }
    public boolean isOpenDoors(BuilderSupport s) { return openDoors.get(s.getExecutionContext()); }
}
