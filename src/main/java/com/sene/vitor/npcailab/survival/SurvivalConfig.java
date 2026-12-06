package com.sene.vitor.npcailab.survival;

import com.sene.vitor.npcailab.config.Tunables;

import java.nio.file.Path;

public final class SurvivalConfig {

    public boolean debug = true;
    public String werewolfRole = "Lab_Werewolf";
    public int tickMillis = 200;

    public int keysNeeded = 3;
    public double keyPickupRadius = 1.6;
    public double exitRadius = 2;
    public String keyParticle = "Block_Treasure_Sparks";
    public String fireParticle = "Impact_Fire";
    public String debugParticle = "Alerted";
    public double markerEverySeconds = 1;

    public double proximityRange = 20;
    public double proximityGain = 0.08;
    public double sightGain = 0.15;
    public double calmDecay = 0.04;
    public double highTension = 0.75;
    public double highSeconds = 25;
    public double breatherSeconds = 40;
    public double lowTension = 0.15;
    public double calmSeconds = 45;
    public double pressureSeconds = 30;
    public double hintEverySeconds = 12;
    public double hintFuzz = 14;

    public double sightRange = 22;
    public double viewSectorDegrees = 140;
    public double nearSenseRange = 2.5;
    public double darkVisibilityCut = 0.6;
    public double darkSightCut = 0.3;
    public double crouchVisibility = 0.6;
    public double torchVisibility = 1.4;
    public double outdoorSight = 1.2;
    public String sightCoverBlocks = "*Hedge*,*Leaves*,*Bush*";
    public double eyeHeight = 2;

    public double scentEveryBlocks = 1.5;
    public double scentLifetimeSeconds = 60;
    public double smellRange = 10;
    public double outdoorSmell = 1.6;
    public double hideFreshScentSeconds = 8;
    public double sniffDistance = 2.5;

    public double arriveDistance = 2;
    public double giveUpSeconds = 20;
    public double pursueSeconds = 3;
    public double searchSeconds = 8;
    public double investigateMinVolume = 0.12;
    public double stalkVolume = 0.5;
    public double commitDistance = 8;
    public double stalkSeconds = 3;
    public double grabDistance = 2.2;
    public double grabDelaySeconds = 0.5;
    public String searchAnimation = "Search";
    public String fearAnimation = "Alerted";

    public String torchItems = "*Torch*";
    public double torchFearDistance = 5;
    public double brazierFearDistance = 6;
    public double fearSeconds = 3;
    public double circleSeconds = 6;
    public double circleRadius = 7;
    public double brazierBurnSeconds = 90;
    public double lightHoldSeconds = 1;
    public double brazierRadius = 1.8;

    public double hideRadius = 1.2;
    public boolean hideNeedsCrouch = true;
    public double doorRadius = 1.5;
    public double doorNoiseDistance = 14;
    public double doorCrouchFactor = 0.4;
    public double doorCooldownSeconds = 3;
    public double lureRadius = 2;
    public double lureNoiseDistance = 30;
    public double lureCooldownSeconds = 10;

    public int hideLearnCount = 2;
    public int torchLearnCount = 3;
    public int lureLearnCount = 2;
    public double checkHideRadius = 18;
    public double checkHideSeconds = 3;

    public static SurvivalConfig load(Path file) {
        return Tunables.load(new SurvivalConfig(), file, "Survival mode tunables: blocks, seconds, tension 0..1. /sv reload");
    }
}
