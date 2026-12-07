package com.sene.vitor.npcailab.config;

import java.nio.file.Path;
import java.util.regex.Pattern;

public final class SensesConfig {

    public boolean debug = true;
    public double minAudible = 0.05;
    public double earHeight = 1.5;
    public String heardParticle = "Alerted";
    public double maxUncertainty = 6;
    public double forgetSeconds = 8;
    public double louderHoldsSeconds = 1;

    public double wallRayLow = 0.4;
    public double wallRayHigh = 1.4;
    public double wallMuffleScale = 0.8;
    public double wallGainFloor = 0.3;
    public String alwaysHeard = "BATS";
    public double alwaysHeardRange = 256;
    public double fullBlockFill = 0.9;
    public double partialBlockMuffle = 0.3;

    public double breakStartDistance = 4;
    public double breakMaxDistance = 15;

    public double stepEveryBlocks = 2;
    public double stepStartDistance = 2;
    public double walkStepDistance = 16;
    public double runStepDistance = 28;
    public double sprintStepDistance = 40;
    public double jumpDistance = 14;
    public double landDistance = 14;
    public double hardLandDistance = 22;

    public double packShareRange = 16;
    public double packShareFactor = 0.8;
    public double packShareMinVolume = 0.15;

    public String scentItems = "*meat*";
    public double scentEveryBlocks = 1.5;

    public String fearBlocks = "*Campfire*,*Fire*,*Brazier*";

    public static boolean matchesAny(String id, String globs) {
        if (id == null || globs == null || globs.isBlank()) return false;
        for (String glob : globs.split(",")) {
            String regex = "(?i)" + Pattern.quote(glob.trim()).replace("*", "\\E.*\\Q");
            if (id.matches(regex)) return true;
        }
        return false;
    }

    public static SensesConfig load(Path file) {
        return Tunables.load(new SensesConfig(), file, "NPC senses tunables, distances in blocks, 0 = off");
    }
}
