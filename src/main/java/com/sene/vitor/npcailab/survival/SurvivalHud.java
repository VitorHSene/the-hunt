package com.sene.vitor.npcailab.survival;

import com.hypixel.hytale.server.core.entity.entities.player.hud.CustomUIHud;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import com.hypixel.hytale.server.core.universe.PlayerRef;

import com.hypixel.hytale.server.core.HytaleServer;

import java.util.Objects;
import java.util.concurrent.TimeUnit;

final class SurvivalHud extends CustomUIHud {

    static final String KEY = "senelab_survival";
    static final int MAX_FADE = 3;
    static final int MAX_VIGNETTE = 4;

    private boolean status;
    private String keys = "", hint = "", debug = "";
    private int fade;
    private boolean letterbox;
    private int vignette;
    private boolean hiddenView;

    SurvivalHud(PlayerRef playerRef) {
        super(playerRef, KEY, 800);
    }

    @Override
    protected void build(UICommandBuilder ui) {
        ui.append("SeneLab/SurvivalHud.ui");
        ui.set("#SvStatus.Visible", status);
        ui.set("#SvKeys.Text", keys);
        ui.set("#SvHintWrap.Visible", !hint.isEmpty());
        ui.set("#SvHint.Text", hint);
        ui.set("#SvDebugWrap.Visible", !debug.isEmpty());
        ui.set("#SvDebug.Text", debug);
        for (int i = 1; i <= MAX_FADE; i++) ui.set("#SvFade" + i + ".Visible", fade >= i);
        ui.set("#SvBarTop.Visible", letterbox);
        ui.set("#SvBarBottom.Visible", letterbox);
        for (int i = 1; i <= MAX_VIGNETTE; i++) ui.set("#SvVig" + i + ".Visible", vignette >= i);
        ui.set("#SvVigHide.Visible", hiddenView);
    }

    synchronized void status(boolean shown, String keysText) {
        if (shown == status && keysText.equals(keys)) return;
        status = shown;
        keys = keysText;
        UICommandBuilder ui = new UICommandBuilder();
        ui.set("#SvStatus.Visible", status);
        ui.set("#SvKeys.Text", keys);
        update(false, ui);
    }

    synchronized void hint(String text) {
        String t = text == null ? "" : text;
        if (t.equals(hint)) return;
        hint = t;
        UICommandBuilder ui = new UICommandBuilder();
        ui.set("#SvHintWrap.Visible", !hint.isEmpty());
        ui.set("#SvHint.Text", hint);
        update(false, ui);
    }

    synchronized void debug(String text) {
        String t = text == null ? "" : text;
        if (Objects.equals(t, debug)) return;
        debug = t;
        UICommandBuilder ui = new UICommandBuilder();
        ui.set("#SvDebugWrap.Visible", !debug.isEmpty());
        ui.set("#SvDebug.Text", debug);
        update(false, ui);
    }

    synchronized void fade(int level) {
        int f = Math.max(0, Math.min(MAX_FADE, level));
        if (f == fade) return;
        fade = f;
        UICommandBuilder ui = new UICommandBuilder();
        for (int i = 1; i <= MAX_FADE; i++) ui.set("#SvFade" + i + ".Visible", fade >= i);
        update(false, ui);
    }

    void fadeTo(int target, double seconds, double delay) {
        int steps = MAX_FADE;
        for (int i = 1; i <= steps; i++) {
            int level = target == 0 ? steps - i : i;
            long at = (long) ((delay + seconds * i / steps) * 1000);
            HytaleServer.get().getTaskScheduler().schedule(() -> fade(level), at, TimeUnit.MILLISECONDS);
        }
    }

    synchronized void letterbox(boolean on) {
        if (on == letterbox) return;
        letterbox = on;
        UICommandBuilder ui = new UICommandBuilder();
        ui.set("#SvBarTop.Visible", letterbox);
        ui.set("#SvBarBottom.Visible", letterbox);
        update(false, ui);
    }

    synchronized void dread(int level, boolean hidden) {
        int v = Math.max(0, Math.min(MAX_VIGNETTE, level));
        if (v == vignette && hidden == hiddenView) return;
        vignette = v;
        hiddenView = hidden;
        UICommandBuilder ui = new UICommandBuilder();
        for (int i = 1; i <= MAX_VIGNETTE; i++) ui.set("#SvVig" + i + ".Visible", vignette >= i);
        ui.set("#SvVigHide.Visible", hiddenView);
        update(false, ui);
    }

    void flash(Survival.Flash kind, double seconds) {
        long ms = Math.max(30, (long) (seconds * 1000));
        switch (kind) {
            case SPOTTED -> pulse("#SvSpotted", ms);
            case WHITE -> pulse("#SvWhite", ms);
            case RED -> {
                pulse("#SvRed1", ms);
                pulse("#SvRed2", ms / 2);
            }
        }
    }

    private void pulse(String id, long ms) {
        show(id, true);
        HytaleServer.get().getTaskScheduler().schedule(() -> show(id, false), ms, TimeUnit.MILLISECONDS);
    }

    private synchronized void show(String id, boolean on) {
        UICommandBuilder ui = new UICommandBuilder();
        ui.set(id + ".Visible", on);
        update(false, ui);
    }
}
