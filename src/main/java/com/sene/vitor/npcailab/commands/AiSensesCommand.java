package com.sene.vitor.npcailab.commands;

import com.sene.vitor.npcailab.config.SensesConfig;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractPlayerCommand;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.sene.vitor.npcailab.hearing.Hearing;

import java.nio.file.Path;

public class AiSensesCommand extends AbstractPlayerCommand {

    private final Hearing hearing;
    private final Path configFile;

    public AiSensesCommand(Hearing hearing, Path configFile) {
        super("aisenses", "Reloads the NPC senses config (hearing, smell, novelty)");
        this.hearing = hearing;
        this.configFile = configFile;
    }

    @Override
    protected void execute(CommandContext ctx, Store<EntityStore> store, Ref<EntityStore> ref,
                           PlayerRef playerRef, World world) {
        try {
            hearing.setConfig(SensesConfig.load(configFile));
            playerRef.sendMessage(Message.raw("Senses config reloaded from " + configFile));
        } catch (IllegalStateException e) {
            playerRef.sendMessage(Message.raw("Senses config not reloaded: " + e.getMessage()));
        }
    }
}
