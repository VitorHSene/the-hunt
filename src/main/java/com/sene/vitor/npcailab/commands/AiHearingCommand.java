package com.sene.vitor.npcailab.commands;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractPlayerCommand;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.sene.vitor.npcailab.hearing.Hearing;
import com.sene.vitor.npcailab.hearing.HearingConfig;

import java.nio.file.Path;

public class AiHearingCommand extends AbstractPlayerCommand {

    private final Hearing hearing;
    private final Path configFile;

    public AiHearingCommand(Hearing hearing, Path configFile) {
        super("aihearing", "Reloads the NPC hearing config");
        this.hearing = hearing;
        this.configFile = configFile;
    }

    @Override
    protected void execute(CommandContext ctx, Store<EntityStore> store, Ref<EntityStore> ref,
                           PlayerRef playerRef, World world) {
        try {
            hearing.setConfig(HearingConfig.load(configFile));
            playerRef.sendMessage(Message.raw("Hearing config reloaded from " + configFile));
        } catch (IllegalStateException e) {
            playerRef.sendMessage(Message.raw("Hearing config not reloaded: " + e.getMessage()));
        }
    }
}
