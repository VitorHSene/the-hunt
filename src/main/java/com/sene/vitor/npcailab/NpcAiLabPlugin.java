package com.sene.vitor.npcailab;

import com.sene.vitor.npcailab.config.SensesConfig;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.plugin.JavaPluginInit;
import com.sene.vitor.npcailab.commands.AiCommand;
import com.sene.vitor.npcailab.commands.AiSensesCommand;
import com.sene.vitor.npcailab.commands.AiSpawnCommand;
import com.hypixel.hytale.server.npc.NPCPlugin;
import com.sene.vitor.npcailab.systems.BreakNoiseSystem;
import com.sene.vitor.npcailab.corecomponents.hearing.builders.BuilderSensorHeardNoise;
import com.sene.vitor.npcailab.hearing.Hearing;
import com.sene.vitor.npcailab.systems.MovementNoiseSystem;
import com.sene.vitor.npcailab.corecomponents.hunt.builders.BuilderSensorHuntScore;

import java.nio.file.Path;
import java.util.logging.Level;

public class NpcAiLabPlugin extends JavaPlugin {

    public NpcAiLabPlugin(JavaPluginInit init) {
        super(init);
    }

    @Override
    protected void setup() {
        Path sensesConfig = getDataDirectory().resolve("senses.properties");
        Hearing hearing = new Hearing(getLogger(), SensesConfig.load(sensesConfig));
        getEntityStoreRegistry().registerSystem(new BreakNoiseSystem(hearing));
        getEntityStoreRegistry().registerSystem(new MovementNoiseSystem(hearing));
        NPCPlugin.get().registerCoreComponentType(BuilderSensorHeardNoise.TYPE, BuilderSensorHeardNoise::new);
        NPCPlugin.get().registerCoreComponentType(BuilderSensorHuntScore.TYPE, BuilderSensorHuntScore::new);

        getCommandRegistry().registerCommand(new AiCommand());
        getCommandRegistry().registerCommand(new AiSpawnCommand());
        getCommandRegistry().registerCommand(new AiSensesCommand(hearing, sensesConfig));
        getLogger().at(Level.INFO).log("[NpcAiLab] ready, senses config at %s", sensesConfig);
    }
}
