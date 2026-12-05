package com.sene.vitor.npcailab;

import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.plugin.JavaPluginInit;
import com.sene.vitor.npcailab.commands.AiCommand;
import com.sene.vitor.npcailab.commands.AiSpawnCommand;

import java.util.logging.Level;

public class NpcAiLabPlugin extends JavaPlugin {

    public NpcAiLabPlugin(JavaPluginInit init) {
        super(init);
    }

    @Override
    protected void setup() {
        getCommandRegistry().registerCommand(new AiCommand());
        getCommandRegistry().registerCommand(new AiSpawnCommand());
        getLogger().at(Level.INFO).log("[NpcAiLab] ready");
    }
}
