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
import com.sene.vitor.npcailab.werewolf.Suspicion;
import com.sene.vitor.npcailab.werewolf.Werewolf;
import com.sene.vitor.npcailab.werewolf.WolfMind;
import com.sene.vitor.npcailab.werewolf.components.builders.BuilderSensorWolfSuspicion;
import org.joml.Vector3d;

import javax.annotation.Nonnull;

public class SensorWolfSuspicion extends SensorBase {

    private final boolean lookBack, providePosition;
    private final double range, min, keep, lookHeight;
    private final int lookSlot;
    private final PositionProvider target = new PositionProvider();

    public SensorWolfSuspicion(@Nonnull BuilderSensorWolfSuspicion b, @Nonnull BuilderSupport s) {
        super(b);
        lookBack = b.isLookBack(s);
        providePosition = b.isProvidePosition(s);
        range = b.getRange(s);
        min = b.getMin(s);
        keep = b.getKeep(s);
        lookHeight = b.getLookHeight(s);
        lookSlot = b.getLookSlot(s);
    }

    @Override
    public boolean matches(@Nonnull Ref<EntityStore> ref, @Nonnull ExecutionSupport support, double dt,
            @Nonnull Store<EntityStore> store) {
        long started = Perf.start();
        boolean result = evaluate(ref, support, dt, store);
        Perf.stop("WolfSuspicion", started);
        return result;
    }

    private boolean evaluate(@Nonnull Ref<EntityStore> ref, @Nonnull ExecutionSupport support, double dt,
            @Nonnull Store<EntityStore> store) {
        target.clear();
        Werewolf wolf = Werewolf.get();
        Vector3d pos = WolfSenses.position(store, ref);
        if (!super.matches(ref, support, dt, store) || wolf == null || pos == null) return false;
        Suspicion.Settings s = wolf.config().suspicion();
        WolfMind mind = WolfMind.of(ref);
        double now = Werewolf.seconds();
        Suspicion.Place p;
        if (lookBack) {
            p = mind.suspicion.lookBack(pos, now, s);
            if (p == null) return false;
            wolf.log("leaving %s, suspicion %.2f (%s): look back %d/%d", wolf.placeName(p.at),
                    p.level(now, s.halfLife()), p.why,
                    p.looks(), mind.suspicion.allowedLooks(p, now, s));
        } else {
            p = mind.suspicion.strongest(pos, range, min, now, s);
            if (p == null) return false;
            if (keep < 1) {
                wolf.log("suspicion: checking %s (%.2f, %s)", wolf.placeName(p.at), p.level(now, s.halfLife()), p.why);
                mind.suspicion.checked(p, keep, now, s);
            }
        }
        if (providePosition) target.setTarget(p.at);
        if (lookSlot >= 0) support.getMarkedEntitySupport().getStoredPosition(lookSlot).set(p.at.x,
                p.at.y + lookHeight, p.at.z);
        return true;
    }

    @Override
    public InfoProvider getSensorInfo() {
        return target;
    }
}
