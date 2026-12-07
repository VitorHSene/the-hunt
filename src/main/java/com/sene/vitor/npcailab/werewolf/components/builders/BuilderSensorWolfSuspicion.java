package com.sene.vitor.npcailab.werewolf.components.builders;

import com.google.gson.JsonElement;
import com.hypixel.hytale.server.npc.asset.builder.Builder;
import com.hypixel.hytale.server.npc.asset.builder.BuilderDescriptorState;
import com.hypixel.hytale.server.npc.asset.builder.BuilderSupport;
import com.hypixel.hytale.server.npc.asset.builder.Feature;
import com.hypixel.hytale.server.npc.asset.builder.holder.BooleanHolder;
import com.hypixel.hytale.server.npc.asset.builder.holder.DoubleHolder;
import com.hypixel.hytale.server.npc.asset.builder.holder.StringHolder;
import com.hypixel.hytale.server.npc.asset.builder.validators.DoubleSingleValidator;
import com.hypixel.hytale.server.npc.asset.builder.validators.StringNotEmptyValidator;
import com.hypixel.hytale.server.npc.corecomponents.builders.BuilderSensorBase;
import com.hypixel.hytale.server.npc.instructions.Sensor;
import com.sene.vitor.npcailab.werewolf.components.SensorWolfSuspicion;

import javax.annotation.Nonnull;

public class BuilderSensorWolfSuspicion extends BuilderSensorBase {

    public static final String TYPE = "WolfSuspicion";

    private final StringHolder mode = new StringHolder(), lookSlot = new StringHolder();
    private final DoubleHolder range = new DoubleHolder(), min = new DoubleHolder(), keep = new DoubleHolder(), lookHeight = new DoubleHolder();
    private final BooleanHolder providePosition = new BooleanHolder();

    @Nonnull @Override public String getShortDescription() { return "A place the wolf finds suspicious"; }

    @Nonnull @Override public String getLongDescription() {
        return "Mode Strongest: the most suspicious place within Range at or above Min; Keep < 1 marks it checked (keeps that fraction). "
                + "Mode LookBack: matches once per look-back the wolf owes a suspicious place it is walking away from. "
                + "Provides the place on the floor; LookSlot also gets it raised by LookHeight.";
    }

    @Nonnull @Override public BuilderDescriptorState getBuilderDescriptorState() { return BuilderDescriptorState.Experimental; }

    @Nonnull @Override public Sensor build(@Nonnull BuilderSupport support) { return new SensorWolfSuspicion(this, support); }

    @Nonnull
    @Override
    public Builder<Sensor> readConfig(@Nonnull JsonElement data) {
        BuilderDescriptorState x = BuilderDescriptorState.Experimental;
        getString(data, "Mode", mode, "Strongest", StringNotEmptyValidator.get(), x, "Strongest or LookBack", null);
        getDouble(data, "Range", range, 24, DoubleSingleValidator.greater0(), x,
                "Strongest: places this close (blocks)", null);
        getDouble(data, "Min", min, 0.3, DoubleSingleValidator.greaterEqual0(), x,
                "Strongest: at or above this suspicion (0..1)", null);
        getDouble(data, "Keep", keep, 1, DoubleSingleValidator.greaterEqual0(), x,
                "Strongest: on a match keep this fraction of its suspicion (1 = untouched)", null);
        getDouble(data, "LookHeight", lookHeight, 1.5, DoubleSingleValidator.greaterEqual0(), x,
                "LookSlot gets the place raised this much", null);
        getString(data, "LookSlot", lookSlot, "", null, x, "Position slot for the raised look point; empty for none",
                null);
        getBoolean(data, "ProvidePosition", providePosition, true, x,
                "false: only a check, so an And takes its position from another sensor", null);
        provideFeature(Feature.Position);
        return this;
    }

    public boolean isLookBack(BuilderSupport s) { return mode.get(s.getExecutionContext()).equalsIgnoreCase("LookBack"); }
    public double getRange(BuilderSupport s) { return range.get(s.getExecutionContext()); }
    public double getMin(BuilderSupport s) { return min.get(s.getExecutionContext()); }
    public double getKeep(BuilderSupport s) { return keep.get(s.getExecutionContext()); }
    public double getLookHeight(BuilderSupport s) { return lookHeight.get(s.getExecutionContext()); }
    public boolean isProvidePosition(BuilderSupport s) { return providePosition.get(s.getExecutionContext()); }

    public int getLookSlot(BuilderSupport s) {
        String name = lookSlot.get(s.getExecutionContext());
        return name == null || name.isEmpty() ? -1 : s.getPositionSlot(name);
    }
}
