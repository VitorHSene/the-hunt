package com.sene.vitor.npcailab.survival;

import com.hypixel.hytale.server.core.universe.PlayerRef;

import java.util.UUID;

public final class Survival {

    private static volatile SurvivalMode mode;

    private Survival() {}

    static void install(SurvivalMode m) {
        mode = m;
    }

    public static void caught(PlayerRef player) {
        if (player != null) caught(player.getUuid());
    }

    public static void caught(UUID player) {
        SurvivalMode m = mode;
        if (m != null) m.caught(player, "api");
    }

    public static boolean isHidden(UUID player) {
        SurvivalMode m = mode;
        return m != null && m.hideSpot(player) != null;
    }

    public static MapLayout.Spot hideSpot(UUID player) {
        SurvivalMode m = mode;
        return m == null ? null : m.hideSpot(player);
    }

    public static boolean torchLit(UUID player) {
        SurvivalMode m = mode;
        return m != null && m.torchLit(player);
    }

    public static Match.State state() {
        SurvivalMode m = mode;
        return m == null ? Match.State.LOBBY : m.match().state();
    }

    public static UUID matchPlayer() {
        SurvivalMode m = mode;
        return m == null ? null : m.match().player();
    }

    public static MapLayout layout() {
        SurvivalMode m = mode;
        return m == null ? new MapLayout() : m.layout();
    }

    public static String worldName() {
        SurvivalMode m = mode;
        return m == null ? null : m.config().worldName;
    }
}
