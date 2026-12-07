package com.sene.vitor.npcailab.werewolf;

import com.sene.vitor.npcailab.config.Tunables;
import com.sene.vitor.npcailab.nav.Body;
import com.sene.vitor.npcailab.nav.WalkGrid;

import java.nio.file.Path;

public final class WerewolfConfig {

    public boolean debug = true;

    public String role = "Lab_Werewolf_Hunter";
    public String preyRole = "Werewolf_Test_Prey";
    public double spawnDelaySeconds = 6;
    public String modelAsset = "Lab_Werewolf";

    public double bodyWidth = 0.6;
    public double bodyHeight = 1.9;
    public int unstuckSkipCells = 3;
    public double unstuckViewDistance = 40;
    public double bodyCrouchHeight = 1.6;
    public int maxStep = 1;
    public int maxJump = 2;
    public int maxDrop = 4;

    public double costStep = 0.5;
    public double costJumpPerBlock = 1;
    public double costDropPerBlock = 0.5;
    public double costDoor = 4;
    public double costCrouch = 1;

    public int pathBudgetPerTick = 4000;
    public int pathMaxExpansions = 200000;

    public double directorEverySeconds = 0.5;
    public double menaceNearDistance = 12;
    public double menacePerSecondNear = 6;
    public double menacePerSecondSeen = 15;
    public double menaceDecayPerSecond = 2;
    public double hintEverySeconds = 20;
    public double hintReachedDistance = 4;
    public double hintMaxSeconds = 60;
    public double hintRadiusCalm = 30;
    public double hintRadiusTense = 8;
    public double menaceBreak = 85;
    public double backStageSeconds = 30;
    public double menaceAfterBreak = 30;
    public String backStageNeverDuring = "Chase,Kill";
    public String backStageBrokenBy = "Rush,Investigate,Chase,Kill";

    public double suspicionHalfLife = 90;
    public double suspicionMergeRadius = 4;
    public double suspicionPlaceRadius = 5;
    public double suspicionNoise = 0.5;
    public double suspicionSeen = 0.6;
    public double suspicionSeenMeter = 0.2;
    public double suspicionLost = 0.8;
    public double suspicionDoor = 0.3;
    public double suspicionHide = 0.35;
    public double suspicionKey = 0.4;
    public double suspicionThrow = 0.3;
    public double suspicionNoticeRange = 10;
    public double suspicionClueSeconds = 180;
    public double suspicionTorch = 0.4;
    public double suspicionTorchRange = 20;
    public double suspicionLogMin = 0.1;
    public double lookBackMin = 0.15;
    public int maxLookBacks = 3;
    public double lookBackSpacing = 4;
    public double debugNoiseSeconds = 4;

    public Suspicion.Settings suspicion() {
        return new Suspicion.Settings(suspicionHalfLife, suspicionMergeRadius, suspicionPlaceRadius, lookBackMin, maxLookBacks, lookBackSpacing);
    }

    public double debugPathRange = 24;
    public double debugEverySeconds = 0.2;
    public String debugParticle = "SeneLab_Debug_Dot";
    public double debugScentSeconds = 30;
    public int debugConeRings = 3;
    public double debugConeDotSpacing = 1.0;
    public String debugStyle = "shapes";
    public String debugLayers = "focused,main,peripheral,close,other,gaze,ray,route,search,noise,scent,director,suspicion";
    public double debugShapeOverlapSeconds = 0.1;
    public boolean debugClearEachRefresh = true;
    public double debugOpacityMin = 0.12;
    public double debugOpacityMax = 0.5;
    public int debugBeamLayers = 3;
    public boolean debugWireframe = false;
    public double debugConeMaxHalfDegrees = 70;
    public double debugRingWidth = 0.12;
    public double debugAreaOpacity = 0.5;
    public double debugLineOpacity = 0.8;
    public double debugLineThickness = 0.05;
    public boolean debugEngineFlags = false;
    public String stepSound = "SFX_Lab_Werewolf_Step";
    public String stepRunSound = "SFX_Lab_Werewolf_Step_Run";
    public double stepStrideWalk = 1.6;
    public double stepStrideRun = 2.4;
    public double stepRunSpeed = 4.5;
    public double stepsEverySeconds = 0.1;
    public String growlSound = "SFX_Bear_Voidtaken_Growl";
    public double growlMinSeconds = 20;
    public double growlMaxSeconds = 45;
    public String soundOnChase = "SFX_Bear_Voidtaken_Roar";
    public String soundOnRush = "SFX_Bear_Voidtaken_Charge_Roar";
    public String soundOnInvestigate = "SFX_Wolf_Alerted";
    public String soundOnKill = "SFX_Bear_Voidtaken_Charge_Roar";
    public double jumpscareSeconds = 1.2;
    public double jumpscareCameraDistance = 1.1;
    public double jumpscareLookDrop = 0.15;
    public String jumpscareSound = "SFX_Bear_Voidtaken_Roar,SFX_Hedera_Scream";
    public double jumpscareVolume = 1.5;
    public String jumpscareAnimation = "Alerted";
    public String jumpscareShake = "Impact_Strong";
    public double jumpscareFadeSeconds = 0.3;
    public String sniffSound = "SFX_Fen_Stalker_Sniff";
    public double sniffMinSeconds = 3;
    public double sniffMaxSeconds = 6;

    public Body body() {
        return new Body(bodyWidth, bodyHeight, bodyCrouchHeight, maxStep, maxJump, maxDrop);
    }

    public WalkGrid.Costs costs() {
        return new WalkGrid.Costs(costStep, costJumpPerBlock, costDropPerBlock, costDoor, costCrouch);
    }

    public static WerewolfConfig load(Path file) {
        return Tunables.load(new WerewolfConfig(), file, "Werewolf tunables (nav body, path budget, director). Behaviour tunables are role JSON parameters.");
    }
}
