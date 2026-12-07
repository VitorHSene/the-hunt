package com.sene.vitor.npcailab.survival;

import com.hypixel.hytale.server.core.command.system.AbstractCommand;
import com.hypixel.hytale.server.core.event.events.player.PlayerDisconnectEvent;
import com.hypixel.hytale.server.core.io.adapter.PacketAdapters;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.universe.world.events.AllWorldsLoadedEvent;
import com.sene.vitor.npcailab.hearing.Hearing;

public final class SurvivalSetup {

    private SurvivalSetup() {}

    public static SurvivalMode install(JavaPlugin plugin, Hearing hearing, AbstractCommand... extraCommands) {
        SurvivalMode mode = new SurvivalMode(plugin.getLogger(), hearing, plugin.getDataDirectory());
        MapInstaller installer = new MapInstaller(mode);
        installer.copyDefaultLayout();
        mode.loadLayout();

        var systems = plugin.getEntityStoreRegistry();
        systems.registerSystem(new SurvivalSystems.UsePre(mode));
        systems.registerSystem(new SurvivalSystems.UsePost(mode));
        systems.registerSystem(new SurvivalSystems.Thrown(mode));
        systems.registerSystem(new SurvivalSystems.HunterDamage(mode));
        systems.registerSystem(new SurvivalSystems.ProtectBreak(mode));
        systems.registerSystem(new SurvivalSystems.ProtectPlace(mode));
        systems.registerSystem(new SurvivalSystems.ProtectDamage(mode));
        PacketAdapters.registerInbound(new InputWatcher(mode));

        SurvivalCommand command = new SurvivalCommand(mode, installer);
        for (AbstractCommand c : extraCommands) command.addSubCommand(c);
        plugin.getCommandRegistry().registerCommand(command);
        plugin.getEventRegistry().registerGlobal(AllWorldsLoadedEvent.class, e -> installer.install());
        plugin.getEventRegistry().registerGlobal(PlayerDisconnectEvent.class,
                e -> mode.onPlayerLeft(e.getPlayerRef().getUuid()));
        return mode;
    }
}
