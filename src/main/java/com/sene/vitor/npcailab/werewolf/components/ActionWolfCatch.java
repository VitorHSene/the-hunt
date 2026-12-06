package com.sene.vitor.npcailab.werewolf.components;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.RemoveReason;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.npc.components.NPCComponent;
import com.hypixel.hytale.server.npc.corecomponents.ActionBase;
import com.hypixel.hytale.server.npc.instructions.ExecutionSupport;
import com.hypixel.hytale.server.npc.sensorinfo.InfoProvider;
import com.sene.vitor.npcailab.survival.Match;
import com.sene.vitor.npcailab.survival.Survival;
import com.sene.vitor.npcailab.werewolf.Werewolf;
import com.sene.vitor.npcailab.werewolf.WolfMind;
import com.sene.vitor.npcailab.werewolf.components.builders.BuilderActionWolfCatch;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.UUID;

public class ActionWolfCatch extends ActionBase {

    public ActionWolfCatch(@Nonnull BuilderActionWolfCatch b) {
        super(b);
    }

    @Override
    public boolean execute(@Nonnull Ref<EntityStore> ref, @Nonnull ExecutionSupport support, @Nullable InfoProvider info, double dt, @Nonnull Store<EntityStore> store) {
        super.execute(ref, support, info, dt, store);
        Ref<EntityStore> target = info != null && info.getPositionProvider() != null ? info.getPositionProvider().getTarget() : null;
        UUID player = target != null ? WolfSenses.uuid(store, target) : null;
        WolfMind mind = WolfMind.of(ref);
        Werewolf w = Werewolf.get();
        if (player != null && Survival.state() == Match.State.RUNNING && player.equals(Survival.matchPlayer())) {
            mind.note("caught the hidden player");
            Survival.caught(player);
        } else if (target != null && target.isValid() && store.getComponent(target, NPCComponent.getComponentType()) instanceof NPCComponent npc
                && npc.getRoleName().startsWith("Werewolf_Test_Prey")) {
            mind.note("caught " + npc.getRoleName());
            store.removeEntity(target, RemoveReason.REMOVE);
        } else {
            mind.note("would catch " + (player == null ? "nobody" : player) + " (no match running)");
        }
        if (w != null) w.log("catch: %s", mind.note);
        return true;
    }
}
