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
import com.sene.vitor.npcailab.nav.WalkGrid;
import com.sene.vitor.npcailab.werewolf.Werewolf;
import com.sene.vitor.npcailab.werewolf.components.builders.BuilderSensorWolfReach;
import org.joml.Vector3d;

import javax.annotation.Nonnull;

public class SensorWolfReach extends SensorBase {

    private final double reach, within;
    private final int slot;
    private long lastLog;
    private final PositionProvider target = new PositionProvider();

    public SensorWolfReach(@Nonnull BuilderSensorWolfReach b, @Nonnull BuilderSupport s) {
        super(b);
        reach = b.getReach(s);
        within = b.getWithin(s);
        slot = b.getTargetSlot(s);
    }

    @Override
    public boolean matches(@Nonnull Ref<EntityStore> ref, @Nonnull ExecutionSupport support, double dt,
            @Nonnull Store<EntityStore> store) {
        long started = Perf.start();
        boolean result = evaluate(ref, support, dt, store);
        Perf.stop("WolfReach", started);
        return result;
    }

    private boolean evaluate(@Nonnull Ref<EntityStore> ref, @Nonnull ExecutionSupport support, double dt,
            @Nonnull Store<EntityStore> store) {
        target.clear();
        Werewolf wolf = Werewolf.get();
        WalkGrid grid = wolf == null ? null : wolf.nav().grid();
        if (!super.matches(ref, support, dt, store) || grid == null) return false;
        Ref<EntityStore> player = support.getMarkedEntitySupport().getMarkedEntityRef(slot);
        if (player == null || !player.isValid()) player = WolfSenses.target(ref, store, 64);
        Vector3d me = WolfSenses.position(store, ref), them = player == null ? null : WolfSenses.position(store,
                player);
        if (me == null || them == null) return false;
        if (within > 0 && (Math.hypot(me.x - them.x, me.z - them.z) > within
                || Math.abs(me.y - them.y) > 2)) return false;
        int from = grid.nearest(me.x, me.y, me.z, 3);
        if (from < 0 || grid.approach(them.x, them.y, them.z, reach, from) < 0) {
            long now = System.currentTimeMillis();
            if (now - lastLog > 1000) {
                lastLog = now;
                wolf.log("reach: no walkable cell within %.1f of the target at %.1f %.1f %.1f%s", reach, them.x,
                        them.y, them.z, from < 0 ? " (the wolf is off the nav)" : "");
            }
            return false;
        }
        target.setTarget(player, store);
        return true;
    }

    @Override
    public InfoProvider getSensorInfo() {
        return target;
    }
}
