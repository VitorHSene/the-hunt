package com.sene.vitor.npcailab.survival;

import com.hypixel.hytale.protocol.GameMode;
import com.hypixel.hytale.protocol.packets.interface_.HudComponent;
import com.sene.vitor.npcailab.survival.MapLayout.Spot;
import org.joml.Vector3d;

import java.util.Set;

/**
 * What survival remembers about one player between ticks: hiding, torch, HUD, and the game mode and
 * HUD to restore after the match.
 */
final class PlayerState {
    Spot hiddenIn;
    Vector3d hideFrom;
    Vector3d lastSafe;
    long offNavSince;
    float hideFromYaw;
    boolean torchLit;
    long lastInteract;
    SurvivalHud hud;
    long lastPageMillis;
    GameMode modeBefore;
    Set<HudComponent> hudBeforeCover;
}
