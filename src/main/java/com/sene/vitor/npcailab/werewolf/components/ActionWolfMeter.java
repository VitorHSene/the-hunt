package com.sene.vitor.npcailab.werewolf.components;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.npc.asset.builder.BuilderSupport;
import com.hypixel.hytale.server.npc.corecomponents.ActionBase;
import com.hypixel.hytale.server.npc.instructions.ExecutionSupport;
import com.hypixel.hytale.server.npc.sensorinfo.InfoProvider;
import com.sene.vitor.npcailab.survival.Survival;
import com.sene.vitor.npcailab.werewolf.WolfMind;
import com.sene.vitor.npcailab.werewolf.components.builders.BuilderActionWolfMeter;
import org.joml.Vector3d;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.UUID;

public class ActionWolfMeter extends ActionBase {

    private final String meter;
    private final double fill, drain, crouch, dark, torch;

    public ActionWolfMeter(@Nonnull BuilderActionWolfMeter b, @Nonnull BuilderSupport s) {
        super(b);
        meter = b.getMeter(s);
        fill = b.getFill(s);
        drain = b.getDrain(s);
        crouch = b.getCrouch(s);
        dark = b.getDark(s);
        torch = b.getTorch(s);
    }

    @Override
    public boolean execute(@Nonnull Ref<EntityStore> ref, @Nonnull ExecutionSupport support, @Nullable InfoProvider info, double dt, @Nonnull Store<EntityStore> store) {
        super.execute(ref, support, info, dt, store);
        Ref<EntityStore> target = info != null && info.getPositionProvider() != null ? info.getPositionProvider().getTarget() : null;
        double seen = 1;
        if (target != null && target.isValid()) {
            Vector3d at = WolfSenses.position(store, target);
            if (dark < 1 && at != null) seen = dark + (1 - dark) * WolfSenses.light(store, at.add(0, 1, 0)) / 15.0;
            UUID uuid = WolfSenses.uuid(store, target);
            if (uuid != null && Survival.torchLit(uuid)) seen = Math.max(seen, torch);
            if (WolfSenses.crouching(store, target)) seen *= crouch;
        }
        WolfMind.of(ref).feed(meter, fill * seen, drain, dt);
        return true;
    }
}
