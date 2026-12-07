package com.sene.vitor.npcailab.werewolf.components.builders;

import com.google.gson.JsonElement;
import com.hypixel.hytale.server.npc.asset.builder.Builder;
import com.hypixel.hytale.server.npc.asset.builder.BuilderDescriptorState;
import com.hypixel.hytale.server.npc.asset.builder.BuilderSupport;
import com.hypixel.hytale.server.npc.asset.builder.holder.DoubleHolder;
import com.hypixel.hytale.server.npc.asset.builder.holder.StringHolder;
import com.hypixel.hytale.server.npc.asset.builder.validators.DoubleRangeValidator;
import com.hypixel.hytale.server.npc.asset.builder.validators.DoubleSingleValidator;
import com.hypixel.hytale.server.npc.asset.builder.validators.StringNotEmptyValidator;
import com.hypixel.hytale.server.npc.corecomponents.builders.BuilderActionBase;
import com.hypixel.hytale.server.npc.instructions.Action;
import com.sene.vitor.npcailab.werewolf.components.ActionWolfMeter;

import javax.annotation.Nonnull;

public class BuilderActionWolfMeter extends BuilderActionBase {

    public static final String TYPE = "WolfMeter";

    private final StringHolder meter = new StringHolder();
    private final DoubleHolder fill = new DoubleHolder(), drain = new DoubleHolder(), crouch = new DoubleHolder(), dark = new DoubleHolder(), torch = new DoubleHolder(),
            nearFill = new DoubleHolder(), nearRange = new DoubleHolder();

    @Nonnull @Override public String getShortDescription() { return "Fill a named detection meter (0..1) while the sensor sees the target"; }

    @Nonnull @Override public String getLongDescription() {
        return "Each tick it runs, Meter rises by Fill per second times the target visibility (lower crouched and in the dark, "
                + "a lit torch raises it). A meter not fed for a moment drains by Drain per second. Read it with the WolfMeter sensor.";
    }

    @Nonnull @Override public BuilderDescriptorState getBuilderDescriptorState() { return BuilderDescriptorState.Experimental; }

    @Nonnull @Override public Action build(@Nonnull BuilderSupport support) { return new ActionWolfMeter(this, support); }

    @Nonnull
    @Override
    public Builder<Action> readConfig(@Nonnull JsonElement data) {
        BuilderDescriptorState x = BuilderDescriptorState.Experimental;
        requireString(data, "Meter", meter, StringNotEmptyValidator.get(), x,
                "Meter name (Focused, Main, Peripheral...)", null);
        getDouble(data, "Fill", fill, 1, DoubleSingleValidator.greaterEqual0(), x,
                "Meter per second at full visibility", null);
        getDouble(data, "Drain", drain, 0.3, DoubleSingleValidator.greaterEqual0(), x,
                "Meter lost per second once not fed", null);
        getDouble(data, "CrouchVisibility", crouch, 1, DoubleRangeValidator.between01(), x,
                "Visibility multiplier for a crouching target", null);
        getDouble(data, "DarkVisibility", dark, 1, DoubleRangeValidator.between01(), x,
                "Visibility in full darkness (1 = light does not matter)", null);
        getDouble(data, "TorchVisibility", torch, 1, DoubleRangeValidator.between01(), x,
                "A player holding a lit torch is at least this visible", null);
        getDouble(data, "NearFill", nearFill, 0, DoubleSingleValidator.greaterEqual0(), x,
                "Extra fill close up: Fill x (1 + NearFill) at the eye, falling to Fill x 1 at NearRange", null);
        getDouble(data, "NearRange", nearRange, 0, DoubleSingleValidator.greaterEqual0(), x,
                "Distance (blocks) where the NearFill boost reaches 0, usually the zone range", null);
        return this;
    }

    public String getMeter(BuilderSupport s) { return meter.get(s.getExecutionContext()); }
    public double getFill(BuilderSupport s) { return fill.get(s.getExecutionContext()); }
    public double getDrain(BuilderSupport s) { return drain.get(s.getExecutionContext()); }
    public double getCrouch(BuilderSupport s) { return crouch.get(s.getExecutionContext()); }
    public double getDark(BuilderSupport s) { return dark.get(s.getExecutionContext()); }
    public double getTorch(BuilderSupport s) { return torch.get(s.getExecutionContext()); }
    public double getNearFill(BuilderSupport s) { return nearFill.get(s.getExecutionContext()); }
    public double getNearRange(BuilderSupport s) { return nearRange.get(s.getExecutionContext()); }
}
