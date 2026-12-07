package com.sene.vitor.npcailab.corecomponents.vision.builders;

import com.google.gson.JsonElement;
import com.hypixel.hytale.server.npc.asset.builder.Builder;
import com.hypixel.hytale.server.npc.asset.builder.BuilderDescriptorState;
import com.hypixel.hytale.server.npc.asset.builder.BuilderSupport;
import com.hypixel.hytale.server.npc.asset.builder.ComponentContext;
import com.hypixel.hytale.server.npc.asset.builder.InstructionType;
import com.hypixel.hytale.server.npc.asset.builder.holder.BooleanHolder;
import com.hypixel.hytale.server.npc.asset.builder.holder.DoubleHolder;
import com.hypixel.hytale.server.npc.asset.builder.validators.DoubleRangeValidator;
import com.hypixel.hytale.server.npc.asset.builder.validators.DoubleSingleValidator;
import com.hypixel.hytale.server.npc.corecomponents.IEntityFilter;
import com.hypixel.hytale.server.npc.corecomponents.builders.BuilderEntityFilterBase;
import com.sene.vitor.npcailab.corecomponents.vision.EntityFilterViewCone;
import com.sene.vitor.npcailab.corecomponents.vision.ViewCone;

import javax.annotation.Nonnull;

public class BuilderEntityFilterViewCone extends BuilderEntityFilterBase {

    public static final String TYPE = "ViewCone";

    private final DoubleHolder horizontal = new DoubleHolder(), up = new DoubleHolder(), down = new DoubleHolder(),
            narrow = new DoubleHolder(), range = new DoubleHolder();
    private final BooleanHolder useHeadPitch = new BooleanHolder();

    @Nonnull @Override public String getShortDescription() { return "Matches entities inside an elliptical 3D view cone around the head's gaze"; }

    @Nonnull @Override public String getLongDescription() {
        return "Tests the target's head and chest from this NPC's eye, in the frame of its head (yaw and pitch): inside when "
                + "(azimuth / (Horizontal/2))^2 + (elevation / Up or Down)^2 <= 1. Horizontal 360 drops the side edge.";
    }

    @Nonnull @Override public IEntityFilter build(@Nonnull BuilderSupport support) { return new EntityFilterViewCone(this, support); }

    @Nonnull @Override public BuilderDescriptorState getBuilderDescriptorState() { return BuilderDescriptorState.Experimental; }

    @Nonnull
    @Override
    public Builder<IEntityFilter> readConfig(@Nonnull JsonElement data) {
        BuilderDescriptorState x = BuilderDescriptorState.Experimental;
        getDouble(data, "Horizontal", horizontal, 120, DoubleRangeValidator.between(0, 360), x,
                "Total width, degrees (360 = all around)", null);
        getDouble(data, "Up", up, 50, DoubleRangeValidator.between(0, 90), x, "Degrees above the gaze", null);
        getDouble(data, "Down", down, 60, DoubleRangeValidator.between(0, 90), x, "Degrees below the gaze", null);
        getDouble(data, "NarrowWithDistance", narrow, 0, DoubleRangeValidator.between01(), x,
                "How much every angle shrinks at Range (0 none, 1 to a point)", null);
        getDouble(data, "Range", range, 0, DoubleSingleValidator.greaterEqual0(), x,
                "The sensor's Range, for NarrowWithDistance (0 = no narrowing)", null);
        getBoolean(data, "UseHeadPitch", useHeadPitch, true, x, "Gaze follows the head's pitch; false = always level",
                null);
        requireContext(InstructionType.Any, ComponentContext.NotSelfEntitySensor);
        requireInstructionType(InstructionType.NPCOnlyInstructions);
        return this;
    }

    public ViewCone getCone(BuilderSupport s) {
        var c = s.getExecutionContext();
        return new ViewCone(horizontal.get(c), up.get(c), down.get(c), narrow.get(c), range.get(c));
    }

    public boolean isUseHeadPitch(BuilderSupport s) { return useHeadPitch.get(s.getExecutionContext()); }
}
