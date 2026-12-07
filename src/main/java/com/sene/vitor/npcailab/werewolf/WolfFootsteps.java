package com.sene.vitor.npcailab.werewolf;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.SoundCategory;
import com.hypixel.hytale.server.core.asset.type.soundevent.config.SoundEvent;
import com.hypixel.hytale.server.core.entity.movement.MovementStatesComponent;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.universe.world.SoundUtil;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.joml.Vector3d;

import java.util.concurrent.ThreadLocalRandom;

final class WolfFootsteps {

    int steps, runSteps;
    private Vector3d last;
    private double walked;
    private long nextGrowlNanos;

    int tick(WerewolfConfig c, Store<EntityStore> store, Ref<EntityStore> wolf, double dt, String state) {
        TransformComponent t = store.getComponent(wolf, TransformComponent.getComponentType());
        if (t == null || dt <= 0) return 0;
        Vector3d at = new Vector3d(t.getPosition());
        voice(c, store, at, state);
        double moved = last == null ? 0 : Math.hypot(at.x - last.x, at.z - last.z);
        last = at;
        WolfMind mind = WolfMind.of(wolf);
        if (mind.killNanos != 0 && moved <= 3) mind.killTopSpeed = Math.max(mind.killTopSpeed, moved / dt);
        MovementStatesComponent m = store.getComponent(wolf, MovementStatesComponent.getComponentType());
        boolean crouched = m != null && (m.getMovementStates().crouching || m.getMovementStates().forcedCrouching);
        if (crouched || moved > 3) {
            walked = 0;
            return 0;
        }
        long now = System.nanoTime();
        if (nextGrowlNanos == 0) nextGrowlNanos = now + growlDelay(c);
        if (now >= nextGrowlNanos) {
            nextGrowlNanos = now + growlDelay(c);
            play(c.growlSound, at.x, at.y + 1.6, at.z, store);
        }
        boolean running = moved / dt >= c.stepRunSpeed;
        double stride = running ? c.stepStrideRun : c.stepStrideWalk;
        walked += moved;
        if (walked < stride) return 0;
        walked -= stride;
        steps++;
        if (running) runSteps++;
        play(running ? c.stepRunSound : c.stepSound, at.x, at.y, at.z, store);
        return running ? 2 : 1;
    }

    private String lastMain = "";
    private long nextSniffNanos;

    private void voice(WerewolfConfig c, Store<EntityStore> store, Vector3d at, String state) {
        String main = state == null ? "" : state.split("\\.")[0];
        if (!main.equals(lastMain)) {
            lastMain = main;
            String sound = switch (main) {
                case "Chase" -> c.soundOnChase;
                case "Rush" -> c.soundOnRush;
                case "Investigate" -> c.soundOnInvestigate;
                case "Kill" -> c.soundOnKill;
                default -> "";
            };
            play(sound, at.x, at.y + 1.6, at.z, store);
            nextSniffNanos = 0;
        }
        if (!main.equals("Search")) return;
        long now = System.nanoTime();
        if (nextSniffNanos == 0) nextSniffNanos = now + (long) (c.sniffMinSeconds * 1e9);
        if (now < nextSniffNanos) return;
        nextSniffNanos = now + (long) ((c.sniffMinSeconds + ThreadLocalRandom.current().nextDouble() * Math.max(0,
                c.sniffMaxSeconds - c.sniffMinSeconds)) * 1e9);
        sniffs++;
        play(c.sniffSound, at.x, at.y + 1.2, at.z, store);
    }

    int sniffs;

    private static long growlDelay(WerewolfConfig c) {
        double s = c.growlMinSeconds + ThreadLocalRandom.current().nextDouble() * Math.max(0,
                c.growlMaxSeconds - c.growlMinSeconds);
        return (long) (s * 1e9);
    }

    private static void play(String id, double x, double y, double z, Store<EntityStore> store) {
        if (id == null || id.isBlank()) return;
        int index = SoundEvent.getAssetMap().getIndex(id);
        if (index >= 0) SoundUtil.playSoundEvent3d(index, SoundCategory.SFX, x, y, z, store);
    }
}
