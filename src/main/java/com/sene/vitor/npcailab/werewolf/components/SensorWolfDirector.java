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
import com.sene.vitor.npcailab.werewolf.Werewolf;
import com.sene.vitor.npcailab.werewolf.WolfMind;
import com.sene.vitor.npcailab.werewolf.components.builders.BuilderSensorWolfDirector;
import com.sene.vitor.npcailab.werewolf.director.Director;

import javax.annotation.Nonnull;

public class SensorWolfDirector extends SensorBase {

    private final boolean back, onlyNew;
    private final PositionProvider target = new PositionProvider();

    public SensorWolfDirector(@Nonnull BuilderSensorWolfDirector b, @Nonnull BuilderSupport s) {
        super(b);
        back = b.getStage(s).equalsIgnoreCase("Back");
        onlyNew = b.isOnlyNew(s);
    }

    @Override
    public boolean matches(@Nonnull Ref<EntityStore> ref, @Nonnull ExecutionSupport support, double dt,
            @Nonnull Store<EntityStore> store) {
        long started = Perf.start();
        boolean result = evaluate(ref, support, dt, store);
        Perf.stop("WolfDirector", started);
        return result;
    }

    private boolean evaluate(@Nonnull Ref<EntityStore> ref, @Nonnull ExecutionSupport support, double dt,
            @Nonnull Store<EntityStore> store) {
        target.clear();
        Werewolf wolf = Werewolf.get();
        if (!super.matches(ref, support, dt, store) || wolf == null) return false;
        Director d = wolf.director();
        if (back) {
            MapLayout.Spot den = Survival.layout().first(MapLayout.Type.den);
            if (d.stage() != Director.Stage.BACK || den == null) return false;
            target.setTarget(den.x, den.y, den.z);
            return true;
        }
        Director.Hint hint = d.hint();
        WolfMind mind = WolfMind.of(ref);
        if (d.stage() != Director.Stage.FRONT || hint == null || (onlyNew && hint.id() <= mind.hintTaken)) return false;
        if (onlyNew) {
            mind.hintTaken = hint.id();
            mind.note(String.format("director hint %d: search near %.0f %.0f %.0f (%s)", hint.id(), hint.at().x,
                    hint.at().y, hint.at().z, hint.why()));
        }
        target.setTarget(hint.at());
        return true;
    }

    @Override
    public InfoProvider getSensorInfo() {
        return target;
    }
}
