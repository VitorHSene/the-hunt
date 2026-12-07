package com.sene.vitor.npcailab.werewolf.components;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.npc.asset.builder.BuilderSupport;
import com.hypixel.hytale.server.npc.corecomponents.SensorBase;
import com.hypixel.hytale.server.npc.instructions.ExecutionSupport;
import com.hypixel.hytale.server.npc.sensorinfo.InfoProvider;
import com.hypixel.hytale.server.npc.sensorinfo.PositionProvider;
import com.sene.vitor.npcailab.Perf;
import com.sene.vitor.npcailab.survival.MapLayout;
import com.sene.vitor.npcailab.survival.Survival;
import com.sene.vitor.npcailab.werewolf.WolfMind;
import com.sene.vitor.npcailab.werewolf.components.builders.BuilderSensorWolfHidden;
import org.joml.Vector3d;

import javax.annotation.Nonnull;
import java.util.List;
import java.util.UUID;

public class SensorWolfHidden extends SensorBase {

    private final double range, angle, fillExposed, fillCovered, minMeter;
    private final List<String> exposed;
    private final PositionProvider target = new PositionProvider();

    public SensorWolfHidden(@Nonnull BuilderSensorWolfHidden b, @Nonnull BuilderSupport s) {
        super(b);
        range = b.getRange(s);
        angle = b.getAngle(s);
        fillExposed = b.getFillExposed(s);
        fillCovered = b.getFillCovered(s);
        minMeter = b.getMinMeter(s);
        exposed = List.of(b.getExposedKinds(s));
    }

    @Override
    public boolean matches(@Nonnull Ref<EntityStore> ref, @Nonnull ExecutionSupport support, double dt,
            @Nonnull Store<EntityStore> store) {
        long started = Perf.start();
        boolean result = evaluate(ref, support, dt, store);
        Perf.stop("WolfHidden", started);
        return result;
    }

    private boolean evaluate(@Nonnull Ref<EntityStore> ref, @Nonnull ExecutionSupport support, double dt,
            @Nonnull Store<EntityStore> store) {
        target.clear();
        if (!super.matches(ref, support, dt, store)) return false;
        WolfMind mind = WolfMind.of(ref);
        Ref<EntityStore> player = WolfSenses.target(ref, store, 64);
        UUID uuid = WolfSenses.uuid(store, player);
        MapLayout.Spot spot = uuid == null ? null : Survival.hideSpot(uuid);
        if (spot == null) {
            mind.hiddenMeter = 0;
            mind.foundHidden = false;
            return false;
        }
        Vector3d me = WolfSenses.position(store, ref);
        if (me != null && !mind.foundHidden) {
            double d = Math.hypot(spot.x - me.x, spot.z - me.z);
            boolean inFront = d <= range && Math.abs(spot.y - me.y) < 2.5 && WolfSenses.angleTo(WolfSenses.headYaw(store, ref), spot.x - me.x, spot.z - me.z) <= angle / 2;
            double fill = exposed.contains(spot.kind) ? fillExposed : fillCovered;
            mind.hiddenMeter = Math.max(0, Math.min(1, mind.hiddenMeter + (inFront ? fill : -fillCovered) * dt));
            if (mind.hiddenMeter >= minMeter) {
                mind.foundHidden = true;
                mind.note(String.format("saw the player hidden in the %s at %.0f %.0f %.0f", spot.kind, spot.x,
                        spot.y, spot.z));
            }
        }
        if (!mind.foundHidden) return false;
        target.setTarget(player, store);
        return true;
    }

    @Override
    public InfoProvider getSensorInfo() {
        return target;
    }
}
