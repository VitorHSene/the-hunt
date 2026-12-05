package com.sene.vitor.npcailab;

import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.plugin.JavaPluginInit;

import java.util.logging.Level;

public class NpcAiLabPlugin extends JavaPlugin {

    public NpcAiLabPlugin(JavaPluginInit init) {
        super(init);
    }

    @Override
    protected void setup() {
        getCommandRegistry().registerCommand(new AiCommand());
        getLogger().at(Level.INFO).log("[NpcAiLab] ready");
    }
}
