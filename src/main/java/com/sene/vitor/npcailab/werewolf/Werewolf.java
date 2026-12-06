package com.sene.vitor.npcailab.werewolf;

import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.server.core.command.system.AbstractCommand;

import java.nio.file.Path;
import java.util.logging.Level;

public final class Werewolf {

    private final HytaleLogger logger;
    private final Path configFile;
    private volatile WerewolfConfig config;
    private final WolfNav nav;

    public Werewolf(HytaleLogger logger, Path dataDir) {
        this.logger = logger;
        this.configFile = dataDir.resolve("werewolf.properties");
        this.config = WerewolfConfig.load(configFile);
        this.nav = new WolfNav(this);
    }

    public WerewolfConfig config() { return config; }
    public WolfNav nav() { return nav; }

    public String reload() {
        config = WerewolfConfig.load(configFile);
        return "Reloaded " + configFile.getFileName() + ". The nav body applies at the next grid build (restart).";
    }

    public AbstractCommand[] commands() {
        return new AbstractCommand[]{new NavCommand(this)};
    }

    void log(String format, Object... args) {
        logger.at(Level.INFO).log("[NpcAiLab] werewolf: %s", String.format(format, args));
    }

    void warn(String format, Object... args) {
        logger.at(Level.WARNING).log("[NpcAiLab] werewolf: %s", String.format(format, args));
    }
}
