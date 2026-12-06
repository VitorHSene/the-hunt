package com.sene.vitor.npcailab.survival;

import com.hypixel.hytale.protocol.InteractionType;
import com.hypixel.hytale.protocol.Packet;
import com.hypixel.hytale.protocol.packets.interaction.SyncInteractionChain;
import com.hypixel.hytale.protocol.packets.interaction.SyncInteractionChains;
import com.hypixel.hytale.protocol.packets.player.ClientReady;
import com.hypixel.hytale.server.core.io.adapter.PlayerPacketFilter;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.sene.vitor.npcailab.config.SensesConfig;

import java.util.UUID;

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
                if (chain.interactionType == InteractionType.Use) {
                    mode.interact(uuid, "F");
                } else if (chain.interactionType == InteractionType.Primary
                        && SensesConfig.matchesAny(chain.itemInHandId, mode.config().throwableItems)) {
                    mode.throwHeld(uuid, null);
                }
            }
        } else if (packet instanceof ClientReady ready && ready.readyForGameplay) {
            mode.onWorld(() -> mode.onPlayerReady(player));
        }
        return false;
    }
}
