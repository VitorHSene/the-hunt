package com.sene.vitor.npcailab.survival;

import com.hypixel.hytale.protocol.InteractionType;
import com.hypixel.hytale.protocol.Packet;
import com.hypixel.hytale.protocol.packets.interaction.SyncInteractionChain;
import com.hypixel.hytale.protocol.packets.interaction.SyncInteractionChains;
import com.hypixel.hytale.protocol.packets.player.ClientMovement;
import com.hypixel.hytale.protocol.packets.player.ClientReady;
import com.hypixel.hytale.server.core.io.adapter.PlayerPacketFilter;
import com.hypixel.hytale.server.core.universe.PlayerRef;

import java.util.UUID;

/**
 * Watches player packets for match input: F to interact, jump or crouch to leave hiding, and the
 * ready signal after joining.
 * Packets arrive off the world thread, so it only hands the input to SurvivalMode.
 */
final class InputWatcher implements PlayerPacketFilter {

    private final SurvivalMode mode;

    InputWatcher(SurvivalMode mode) {
        this.mode = mode;
    }

    @Override
    public boolean test(PlayerRef player, Packet packet) {
        if (packet instanceof SyncInteractionChains sync && sync.updates != null) {
            UUID uuid = player.getUuid();
            if (!uuid.equals(mode.match().player())) return false;
            for (SyncInteractionChain chain : sync.updates) {
                if (chain == null || !chain.initial) continue;
                if (chain.interactionType == InteractionType.Use) mode.interact(uuid, "F");
            }
        } else if (packet instanceof ClientMovement move && move.movementStates != null
                && (move.movementStates.jumping
                        || move.movementStates.crouching) && mode.hideSpot(player.getUuid()) != null) {
            mode.leaveHiding(player.getUuid(), move.movementStates.jumping ? "jump" : "crouch");
        } else if (packet instanceof ClientReady ready && ready.readyForGameplay) {
            mode.onWorld(() -> mode.onPlayerReady(player));
        }
        return false;
    }
}
