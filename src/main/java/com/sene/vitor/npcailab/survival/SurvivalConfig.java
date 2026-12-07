package com.sene.vitor.npcailab.survival;

import com.sene.vitor.npcailab.config.Tunables;

import java.nio.file.Path;

public final class SurvivalConfig {

    public boolean debug = true;

    public String worldName = "survival";
    final String mapName = "facility";
    final int mapOriginX = 2000;
    final int mapOriginY = 63;
    final int mapOriginZ = 300;
    public boolean joinOpensPlay = true;
    public boolean protectMap = true;

    public int keysNeeded = 2;
    public double endResetSeconds = 8;
    public double caughtScreenSeconds = 2.5;
    public boolean retryPlaysIntro = false;
    public boolean clearInventory = true;
    public boolean environmentDamage = false;
    public double oobSeconds = 1.0;
    public String matchGameMode = "Adventure";
    public String matchHud = "Hotbar,Reticle,EventTitle,Chat,Notifications,Health";
    public String torchItem = "Furniture_Crude_Torch";
    public String torchItems = "*Torch*";
    public String keyItem = "Coffer_Key";
    public String keyParticle = "SeneLab_Interact_Glint";
    public double markerEverySeconds = 1;
    public double hintRange = 10;
    public double hintEverySeconds = 1;
    public String hintParticle = "SeneLab_Interact_Glint";
    public String hintColorHide = "#9fd8ff";
    public String hintColorKey = "#ffd34a";
    public String hintColorThrowable = "#ffb070";
    public String hintColorDoor = "#ff6a5a";
    public double guideRange = 24;
    public double guideEverySeconds = 2;
    public int guideLength = 16;
    public int guideSpacing = 2;
    public int guideMaxNodes = 20000;
    public String guideParticle = "SeneLab_Interact_Glint";
    public String rewardItems = "Armor_Iron_Head,Armor_Iron_Chest,Armor_Iron_Hands,Armor_Iron_Legs,Weapon_Shield_Iron";
    public double secretRadius = 2.5;
    public String doorBlock = "Wood_Blackwood_Planks";
    public String doorUnlockSound = "SFX_Door_Ancient_Open";
    public String doorLockedSound = "SFX_Door_Ancient_Close";

    public double interactRange = 3.5;
    public double interactAimRadius = 1.2;
    public int interactCooldownMillis = 300;

    public double hidePeekHigh = 1.5;
    public double hidePeekLow = 0.5;
    public double hidePeekPitchDegrees = -8;
    public double hidePeekForward = 0.85;
    public boolean hideLeaveOnJump = true;
    public int hideLeaveGraceMillis = 600;
    public double hideDrift = 0.6;

    public double doorNoise = 12;
    public double doorFastNoise = 24;
    public double doorCrouchNoise = 5;
    public String doorBlocks = "*Door*";

    public double throwNoise = 28;
    public String throwBreakSound = "SFX_Stone_Break";
    public String throwBreakParticle = "Stone_Death";
    public double throwMaxSeconds = 6;
    public String throwableBlock = "Rubble_Stone_Medium";
    public String throwItem = "Lab_Throw_Rubble";
    public String hideFurniture = "wardrobe=Furniture_Human_Ruins_Wardrobe,bed=Furniture_Human_Ruins_Bed,table=Furniture_Human_Ruins_Table,chest=Furniture_Human_Ruins_Chest_Small";

    public double keyNoise = 6;

    public double batsRadius = 4;
    public int batsCount = 3;
    public double batsSeconds = 8;
    public double batsNoise = 20;
    public double batsCooldownSeconds = 120;
    public String batsRole = "Bat";
    public String batsSound = "SFX_Bat_Alerted";

    public boolean introEnabled = true;
    public boolean introWolf = true;
    public String introWolfAnimation = "Alerted";
    public double introWolfAnimationDelay = 1.0;
    public int introWolfLight = 6;
    public String introWolfSound = "SFX_Bear_Voidtaken_Roar";
    public String introWolfShake = "Lab_Werewolf_Chase";
    public String introWolfCues = "SFX_Lab_Wolf_Breath@1.0,SFX_Lab_Wolf_Growl_Far@3.0,SFX_Lab_Wolf_Growl_Low@5.0";
    public boolean introLetterbox = true;
    public double introFallbackSeconds = 4;
    public double introFadeSeconds = 0.8;

    public String hunterRole = "Lab_Werewolf";
    public double hunterSpawnDelaySeconds = 6;

    public double overlayRange = 40;
    public String overlayParticle = "Alerted";

    public int tickMillis = 100;

    public static SurvivalConfig load(Path file) {
        return Tunables.load(new SurvivalConfig(), file,
                "Survival mode tunables: blocks and seconds. /sv reload applies them.");
    }
}
