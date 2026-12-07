package com.sene.vitor.npcailab.werewolf.components;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.modules.entity.EntityModule;
import com.hypixel.hytale.server.core.universe.Universe;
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
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;

public class ActionWolfMarkSearched extends ActionBase {

    private final double findChance;

    public ActionWolfMarkSearched(@Nonnull BuilderActionWolfMarkSearched b, @Nonnull BuilderSupport s) {
        super(b);
        findChance = b.getFindChance(s);
    }

    private static Ref<EntityStore> hiderIn(Store<EntityStore> store, MapLayout.Spot spot, UUID player,
            MapLayout.Spot playerSpot) {
        if (player != null && playerSpot == spot) {
            var p = Universe.get().getPlayer(player);
            if (p != null && p.getReference() != null && p.getReference().isValid()) return p.getReference();
        }
        List<Ref<EntityStore>> near = new ArrayList<>();
        store.getResource(EntityModule.get().getEntitySpatialResourceType())
                .getSpatialStructure().collect(new Vector3d(spot.x, spot.y, spot.z), 1.5, near);
        for (Ref<EntityStore> r : near) if (r.isValid() && EntityFilterWolfHidden.isHidden(store, r)) return r;
        return null;
    }

    @Override
    public boolean execute(@Nonnull Ref<EntityStore> ref, @Nonnull ExecutionSupport support,
            @Nullable InfoProvider info, double dt, @Nonnull Store<EntityStore> store) {
        super.execute(ref, support, info, dt, store);
        WolfMind mind = WolfMind.of(ref);
        long now = System.currentTimeMillis();
        if (mind.searchKind.equals("Room")) {
            mind.searchedRooms.put(mind.searchId, now);
            mind.note("searched room " + mind.searchId);
        } else if (mind.searchKind.equals("HideSpot")) {
            mind.searchedSpots.put(mind.searchId, now);
            mind.spotsOpened++;
            List<MapLayout.Spot> spots = Survival.layout().spots(MapLayout.Type.hide);
            UUID player = Survival.matchPlayer();
            MapLayout.Spot hidden = player == null ? null : Survival.hideSpot(player);
            MapLayout.Spot spot = mind.searchId >= 0 && mind.searchId < spots.size() ? spots.get(mind.searchId) : null;
            Ref<EntityStore> inside = spot == null ? null : hiderIn(store, spot, player, hidden);
            boolean there = inside != null;
            boolean found = there && ThreadLocalRandom.current().nextDouble() < findChance;
            if (found) {
                mind.foundHidden = true;
                support.getMarkedEntitySupport().setMarkedEntity("LockedTarget", inside);
                mind.feed("Focused", 1000, 0.3, 1);
            }
            mind.note(String.format("opened hiding spot %d%s", mind.searchId,
                    there ? (found ? ": the player is in it" : ": the player is in it, missed them") : ", empty"));
        }
        Werewolf w = Werewolf.get();
        if (w != null) w.log("search: %s", mind.note);
        mind.searchKind = "";
        mind.searchId = -1;
        mind.searchAt = null;
        return true;
    }
}
