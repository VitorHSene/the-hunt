package com.sene.vitor.npcailab.werewolf.components;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.npc.asset.builder.BuilderSupport;
import com.hypixel.hytale.server.npc.corecomponents.ActionBase;
import com.hypixel.hytale.server.npc.instructions.ExecutionSupport;
import com.hypixel.hytale.server.npc.sensorinfo.InfoProvider;
import com.sene.vitor.npcailab.werewolf.WolfMind;
import com.sene.vitor.npcailab.werewolf.components.builders.BuilderActionWolfKill;
import org.joml.Vector3d;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

public class ActionWolfKill extends ActionBase {

    private final String zone;

    public ActionWolfKill(@Nonnull BuilderActionWolfKill b, @Nonnull BuilderSupport s) {
        super(b);
        zone = b.getZone(s);
    }

    @Override
    public boolean execute(@Nonnull Ref<EntityStore> ref, @Nonnull ExecutionSupport support,
            @Nullable InfoProvider info, double dt, @Nonnull Store<EntityStore> store) {
        super.execute(ref, support, info, dt, store);
        Ref<EntityStore> target = info != null && info.getPositionProvider() != null ? info.getPositionProvider().getTarget() : null;
        Vector3d me = WolfSenses.position(store,
                ref), them = target == null || !target.isValid() ? null : WolfSenses.position(store, target);
        WolfMind mind = WolfMind.of(ref);
        mind.killNanos = System.nanoTime();
        mind.killZone = zone;
        mind.killTopSpeed = 0;
        mind.killDistance = me == null || them == null ? -1 : me.distance(them);
        mind.killTarget = WolfSenses.name(store, target);
        mind.note(String.format("kill: spotted %s at %.1f b (%s)", mind.killTarget, mind.killDistance, zone));
        return true;
    }
}
