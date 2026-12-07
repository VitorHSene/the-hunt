package com.sene.vitor.npcailab.survival;

import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.packets.interface_.CustomPageLifetime;
import com.hypixel.hytale.protocol.packets.interface_.CustomUIEventBindingType;
import com.hypixel.hytale.protocol.packets.interface_.Page;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.entity.entities.player.pages.InteractiveCustomUIPage;
import com.hypixel.hytale.server.core.ui.builder.EventData;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

final class PlayPage extends InteractiveCustomUIPage<PlayPage.Data> {

    static String credit(String map) {
        return "a2".equals(map) ? "Mod by VitorHS  -  Build by Nighthearted (expanded, ported and modified by VitorHS)" : "Mod by VitorHS";
    }

    private final SurvivalMode mode;
    private final String info;
    private final boolean retry;

    PlayPage(PlayerRef playerRef, SurvivalMode mode, String info) {
        this(playerRef, mode, info, false);
    }

    PlayPage(PlayerRef playerRef, SurvivalMode mode, String info, boolean retry) {
        super(playerRef, retry ? CustomPageLifetime.CantClose : CustomPageLifetime.CanDismiss, Data.CODEC);
        this.mode = mode;
        this.info = info == null ? "" : info;
        this.retry = retry;
    }

    @Override
    public void build(Ref<EntityStore> ref, UICommandBuilder ui, UIEventBuilder events, Store<EntityStore> store) {
        ui.append("Pages/SeneLab/SurvivalPlay.ui");
        if (retry) {
            ui.set("#SvTitle.Text", "IT FOUND YOU");
            ui.set("#SvPlayBtn.Text", "Try again");
        }
        ui.set("#SvSub.Text", retry ? "The night starts over. The keys will be somewhere else."
                : "Something hunts these halls. Find the " + mode.config().keysNeeded
                + " keys and open the old door. Hide, keep quiet, and mind your torch.");
        ui.set("#SvInfo.Text", info);
        ui.set("#SvCredit.Text", credit(mode.config().mapName));
        events.addEventBinding(CustomUIEventBindingType.Activating, "#SvPlayBtn",
                new EventData().put("Action", "PLAY"), false);
    }

    @Override
    public void handleDataEvent(Ref<EntityStore> ref, Store<EntityStore> store, Data data) {
        super.handleDataEvent(ref, store, data);
        if (!"PLAY".equals(data.action)) return;
        Player player = store.getComponent(ref, Player.getComponentType());
        if (player != null) player.getPageManager().setPage(ref, store, Page.None);
        if (retry) mode.retry(playerRef.getUuid());
        else mode.requestPlay(playerRef.getUuid());
    }

    static final class Data {
        static final BuilderCodec<Data> CODEC = BuilderCodec.builder(Data.class, Data::new)
                .addField(new KeyedCodec<>("Action", Codec.STRING), (d, v) -> d.action = v, d -> d.action)
                .build();
        String action;
    }
}
