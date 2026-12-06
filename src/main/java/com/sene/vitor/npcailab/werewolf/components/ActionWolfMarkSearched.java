package com.sene.vitor.npcailab.werewolf.components;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.npc.asset.builder.BuilderSupport;
import com.hypixel.hytale.server.npc.corecomponents.ActionBase;
import com.hypixel.hytale.server.npc.instructions.ExecutionSupport;
import com.hypixel.hytale.server.npc.sensorinfo.InfoProvider;
import com.sene.vitor.npcailab.survival.MapLayout;
import com.sene.vitor.npcailab.survival.Survival;
import com.sene.vitor.npcailab.werewolf.Werewolf;
import com.sene.vitor.npcailab.werewolf.WolfMind;
import com.sene.vitor.npcailab.werewolf.components.builders.BuilderActionWolfMarkSearched;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public class ActionWolfMarkSearched extends ActionBase {

    private final double findChance;

    public ActionWolfMarkSearched(@Nonnull BuilderActionWolfMarkSearched b, @Nonnull BuilderSupport s) {
        super(b);
        findChance = b.getFindChance(s);
    }

    @Override
    public boolean execute(@Nonnull Ref<EntityStore> ref, @Nonnull ExecutionSupport support, @Nullable InfoProvider info, double dt, @Nonnull Store<EntityStore> store) {
        super.execute(ref, support, info, dt, store);
        WolfMind mind = WolfMind.of(ref);
        long now = System.currentTimeMillis();
        if (mind.searchKind.equals("Room")) {
            mind.searchedRooms.put(mind.searchId, now);
            mind.note("searched room " + mind.searchId);
        } else if (mind.searchKind.equals("HideSpot")) {
            mind.searchedSpots.put(mind.searchId, now);
            List<MapLayout.Spot> spots = Survival.layout().spots(MapLayout.Type.hide);
            UUID player = Survival.matchPlayer();
            MapLayout.Spot hidden = player == null ? null : Survival.hideSpot(player);
            boolean there = hidden != null && mind.searchId >= 0 && mind.searchId < spots.size() && spots.get(mind.searchId) == hidden;
            boolean found = there && ThreadLocalRandom.current().nextDouble() < findChance;
            if (found) mind.foundHidden = true;
            mind.note(String.format("opened hiding spot %d%s", mind.searchId, there ? (found ? ": the player is in it" : ": the player is in it, missed them") : ", empty"));
        }
        Werewolf w = Werewolf.get();
        if (w != null) w.log("search: %s", mind.note);
        mind.searchKind = "";
        mind.searchId = -1;
        mind.searchAt = null;
        return true;
    }
}
