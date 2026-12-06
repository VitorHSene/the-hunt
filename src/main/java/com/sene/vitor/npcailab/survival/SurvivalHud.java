package com.sene.vitor.npcailab.survival;

import com.hypixel.hytale.server.core.entity.entities.player.hud.CustomUIHud;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import com.hypixel.hytale.server.core.universe.PlayerRef;

import java.util.Objects;

final class SurvivalHud extends CustomUIHud {

    static final String KEY = "senelab_survival";
    static final int MAX_FADE = 3;

    private boolean status;
    private String keys = "", torch = "", hint = "", debug = "";
    private int fade;
    private boolean letterbox;

    SurvivalHud(PlayerRef playerRef) {
        super(playerRef, KEY, 800);
    }

    @Override
    protected void build(UICommandBuilder ui) {
        ui.append("SeneLab/SurvivalHud.ui");
        ui.set("#SvStatus.Visible", status);
        ui.set("#SvKeys.Text", keys);
        ui.set("#SvTorch.Text", torch);
        ui.set("#SvHintWrap.Visible", !hint.isEmpty());
        ui.set("#SvHint.Text", hint);
        ui.set("#SvDebugWrap.Visible", !debug.isEmpty());
        ui.set("#SvDebug.Text", debug);
        for (int i = 1; i <= MAX_FADE; i++) ui.set("#SvFade" + i + ".Visible", fade >= i);
        ui.set("#SvBarTop.Visible", letterbox);
        ui.set("#SvBarBottom.Visible", letterbox);
    }

    synchronized void status(boolean shown, String keysText, String torchText) {
        if (shown == status && keysText.equals(keys) && torchText.equals(torch)) return;
        status = shown;
        keys = keysText;
        torch = torchText;
        UICommandBuilder ui = new UICommandBuilder();
        ui.set("#SvStatus.Visible", status);
        ui.set("#SvKeys.Text", keys);
        ui.set("#SvTorch.Text", torch);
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

    synchronized void letterbox(boolean on) {
        if (on == letterbox) return;
        letterbox = on;
        UICommandBuilder ui = new UICommandBuilder();
        ui.set("#SvBarTop.Visible", letterbox);
        ui.set("#SvBarBottom.Visible", letterbox);
        update(false, ui);
    }
}
