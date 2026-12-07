package com.sene.vitor.npcailab;

import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.plugin.JavaPluginInit;
import com.hypixel.hytale.server.npc.NPCPlugin;
import com.sene.vitor.npcailab.commands.AiCommand;
import com.sene.vitor.npcailab.commands.AiLabCommand;
import com.sene.vitor.npcailab.commands.AiSensesCommand;
import com.sene.vitor.npcailab.commands.AiSpawnCommand;
import com.sene.vitor.npcailab.config.SensesConfig;
import com.sene.vitor.npcailab.corecomponents.hearing.builders.BuilderSensorHeardNoise;
import com.sene.vitor.npcailab.corecomponents.hunt.builders.BuilderSensorHuntScore;
import com.sene.vitor.npcailab.corecomponents.novelty.builders.BuilderSensorNovelThing;
import com.sene.vitor.npcailab.corecomponents.rest.builders.BuilderSensorRestSpot;
import com.sene.vitor.npcailab.corecomponents.vision.builders.BuilderEntityFilterViewCone;
import com.sene.vitor.npcailab.corecomponents.scent.builders.BuilderSensorScentTrail;
import com.sene.vitor.npcailab.hearing.Hearing;
import com.sene.vitor.npcailab.survival.SurvivalMode;
import com.sene.vitor.npcailab.survival.SurvivalSetup;
import com.sene.vitor.npcailab.systems.BreakNoiseSystem;
import com.sene.vitor.npcailab.systems.MovementNoiseSystem;
import com.sene.vitor.npcailab.systems.PerfTickSystem;
import com.sene.vitor.npcailab.systems.PlaceNoveltySystem;
import com.sene.vitor.npcailab.systems.ScentTrailSystem;
import com.sene.vitor.npcailab.werewolf.Werewolf;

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
        getEntityStoreRegistry().registerSystem(new PlaceNoveltySystem(hearing));
        getEntityStoreRegistry().registerSystem(new ScentTrailSystem(hearing));
        getEntityStoreRegistry().registerSystem(new PerfTickSystem());

        NPCPlugin npc = NPCPlugin.get();
        npc.registerCoreComponentType(BuilderSensorHeardNoise.TYPE, BuilderSensorHeardNoise::new);
        npc.registerCoreComponentType(BuilderSensorHuntScore.TYPE, BuilderSensorHuntScore::new);
        npc.registerCoreComponentType(BuilderSensorNovelThing.TYPE, BuilderSensorNovelThing::new);
        npc.registerCoreComponentType(BuilderSensorScentTrail.TYPE, BuilderSensorScentTrail::new);
        npc.registerCoreComponentType(BuilderSensorRestSpot.TYPE, BuilderSensorRestSpot::new);
        npc.registerCoreComponentType(BuilderEntityFilterViewCone.TYPE, BuilderEntityFilterViewCone::new);

        getCommandRegistry().registerCommand(new AiCommand());
        getCommandRegistry().registerCommand(new AiSpawnCommand());
        getCommandRegistry().registerCommand(new AiLabCommand());
        getCommandRegistry().registerCommand(new AiSensesCommand(hearing, sensesConfig));

        Werewolf werewolf = new Werewolf(this);
        survival = SurvivalSetup.install(this, hearing, werewolf.commands());
        getLogger().at(Level.INFO).log("[NpcAiLab] ready, senses config at %s", sensesConfig);
    }

    private SurvivalMode survival;

    @Override
    protected void shutdown() {
        if (survival != null) survival.shutdown();
    }
}
