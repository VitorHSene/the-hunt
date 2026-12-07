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
    public int maxJump = 4;
    public int maxDrop = 16;

    public int leapMinUp = 2;
    public int leapMinDrop = 2;
    public double leapWindUpSeconds = 0.35;
    public double leapSeconds = 0.3;
    public double leapSecondsPerBlock = 0.05;
    public double leapArc = 0.8;
    public String leapSound = "SFX_Lab_Werewolf_Step_Run";
    public String leapLandSound = "SFX_Stone_Land";
    public String leapLandParticle = "Block_Land_Hard_Dust";

    public String breakBlocks = "Furniture_Village_Trapdoor*,*Fence_Gate*,Furniture_Human_Ruins_Wardrobe,Furniture_Human_Ruins_Table*";
    public double breakSeconds = 0.8;
    public String breakSound = "SFX_Wood_Break";
    public String breakParticle = "Block_Break_Dust";
    public double costBreak = 12;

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
    public double hintTenseMenace = 60;
    public String searchSpotsByKeys = "0,2,3,4";
    public String sightScaleByKeys = "1,1,1.3,1.5";
    public int guardFromKeys = 3;
    public double guardRadius = 24;
    public double guardMinDistance = 6;

    public static double byKeys(String list, int keys) {
        String[] values = list.split(",");
        String value = values[Math.max(0, Math.min(keys, values.length - 1))].trim();
        return value.isEmpty() ? 0 : Double.parseDouble(value);
    }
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
        return new Suspicion.Settings(suspicionHalfLife, suspicionMergeRadius, suspicionPlaceRadius, lookBackMin,
                maxLookBacks, lookBackSpacing);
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
    public double callMinSeconds = 15;
    public double callMaxSeconds = 40;
    public String callPatrol = "SFX_Lab_Wolf_Growl_Far,SFX_Lab_Wolf_Breath,SFX_Lab_Wolf_Sniff";
    public double callPatrolVolume = 1;
    public String callSearch = "SFX_Lab_Wolf_Growl_Low,SFX_Lab_Wolf_Growl_Far,SFX_Lab_Wolf_Sniff";
    public double callSearchVolume = 1.4;
    public String callInvestigate = "SFX_Lab_Wolf_Growl_Low,SFX_Lab_Wolf_Sniff";
    public double callInvestigateVolume = 1.4;
    public String callBackStage = "SFX_Lab_Wolf_Call";
    public double callBackStageVolume = 1.6;
    public String soundOnChase = "SFX_Bear_Voidtaken_Roar";
    public String soundOnRush = "SFX_Bear_Voidtaken_Charge_Roar";
    public String soundOnInvestigate = "SFX_Lab_Wolf_Growl_Low";
    public String soundOnKill = "SFX_Bear_Voidtaken_Charge_Roar";
    public double jumpscareSeconds = 1.2;
    public double jumpscareWolfDistance = 1.6;
    public double jumpscareFaceHeight = 2.3;
    public String jumpscareSound = "SFX_Bear_Voidtaken_Roar";
    public double jumpscareVolume = 1.5;
    public String jumpscareAnimation = "Alerted";
    public String jumpscareShake = "Lab_Werewolf_Jumpscare";
    public double jumpscareShakeIntensity = 0;
    public double jumpscareFlashSeconds = 0.12;
    public double jumpscareFadeSeconds = 0.3;
    public String sniffSound = "SFX_Lab_Wolf_Sniff";
    public double sniffMinSeconds = 3;
    public double sniffMaxSeconds = 6;
    public String breathSound = "SFX_Lab_Wolf_Breath";
    public double breathVolume = 1;
    public double breathRange = 8;
    public double breathMinSeconds = 2.5;
    public double breathMaxSeconds = 4.5;
    public String breathStates = "Patrol,Hunt,Search,Investigate,BackStage";
    public String creakSound = "SFX_Lab_Creak";
    public double creakVolume = 0.6;
    public double creakMinSeconds = 14;
    public double creakMaxSeconds = 32;
    public double creakMinDistance = 5;
    public double creakMaxDistance = 12;

    public boolean fxVignette = false;
    public boolean fxHeartbeat = false;
    public double fxDreadNear = 4;
    public double fxDreadFar = 28;
    public String fxDreadStates = "Kill=1,Chase=1,Rush=1,Hunt=0.9,Search=0.8,Investigate=0.75,Patrol=0.55,BackStage=0";
    public double fxDreadStateDefault = 0.6;
    public double fxDreadSeenBoost = 0.5;
    public String fxHeartSound = "SFX_Lab_Heartbeat";
    public double fxHeartMinDread = 0.25;
    public double fxHeartSlowSeconds = 1.25;
    public double fxHeartFastSeconds = 0.5;
    public double fxHeartVolumeMin = 0.35;
    public double fxHeartVolumeMax = 1.3;
    public boolean fxSpotted = true;
    public double fxSpottedMeter = 0.25;
    public double fxSpottedCooldown = 5;
    public double fxSpottedSeconds = 0.35;
    public boolean fxHit = true;
    public String fxHitStates = "Chase,Kill";
    public double fxHitFlashSeconds = 0.4;
    public String fxHitShake = "Lab_Werewolf_Chase";
    public double fxHitShakeIntensity = 0;
    public boolean fxStepShake = false;
    public String fxStepShakes = "Lab_Werewolf_Step_Heavy@5,Lab_Werewolf_Step@9,Lab_Werewolf_Step_Light@14";
    public double fxStepShakeIntensity = 0;
    public boolean fxHidden = true;
    public String fxBreathSound = "";
    public double fxBreathSeconds = 3.6;
    public double fxBreathVolume = 0.9;
    public double fxHiddenNearDistance = 7;
    public double fxHiddenNearDread = 0.95;
    public int fxHiddenVignetteMax = 1;
    public double fxHiddenHeartScale = 0.4;
    public boolean fxHiddenStepShake = false;
    public boolean fxLog = true;
    public int fxLogBeats = 10;

    public Body body() {
        return new Body(bodyWidth, bodyHeight, bodyCrouchHeight, maxStep, maxJump, maxDrop);
    }

    public WalkGrid.Costs costs() {
        return new WalkGrid.Costs(costStep, costJumpPerBlock, costDropPerBlock, costDoor, costCrouch, costBreak);
    }

    public static WerewolfConfig load(Path file) {
        return Tunables.load(new WerewolfConfig(), file,
                "Werewolf tunables (nav body, path budget, director). Behaviour tunables are role JSON parameters.");
    }
}
