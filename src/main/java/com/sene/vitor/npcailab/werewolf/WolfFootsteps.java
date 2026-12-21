package com.sene.vitor.npcailab.werewolf;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.SoundCategory;
import com.hypixel.hytale.server.core.asset.type.soundevent.config.SoundEvent;
import com.hypixel.hytale.server.core.entity.movement.MovementStatesComponent;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.universe.world.SoundUtil;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.sene.vitor.npcailab.survival.Survival;
import org.joml.Vector3d;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import java.util.concurrent.ThreadLocalRandom;

/**
 * The wolf's sounds: footsteps, a voice line on each state change, sniffs while searching, breathing
 * near the player, creaks and calls.
 * A step plays per stride of flat distance, so step speed follows how fast the wolf really moves.
 * Moves over 3 blocks in one tick (leaps, teleports) and crouching make no steps.
 */
final class WolfFootsteps {

    int steps, runSteps;
    private Vector3d last;
    private double walked;
    private long nextCallNanos;

    int tick(WerewolfConfig c, Store<EntityStore> store, Ref<EntityStore> wolf, double dt, String state) {
        TransformComponent t = store.getComponent(wolf, TransformComponent.getComponentType());
        if (t == null || dt <= 0) return 0;
        Vector3d at = new Vector3d(t.getPosition());
        voice(c, store, at, state);
        presence(c, store, at, state);
        call(c, store, at, state);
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

    private long nextBreathNanos;
    private long nextCreakNanos;
    private final Set<String> told = new HashSet<>();

    private void presence(WerewolfConfig c, Store<EntityStore> store, Vector3d wolf, String state) {
        Vector3d player = matchPlayer(store);
        if (player == null) return;
        long now = System.nanoTime();
        String main = state == null ? "" : state.split("\\.")[0];
        double distance = wolf.distance(player);
        if (distance <= c.breathRange && listed(c.breathStates, main) && now >= nextBreathNanos) {
            nextBreathNanos = now + between(c.breathMinSeconds, c.breathMaxSeconds);
            play(c.breathSound, wolf.x, wolf.y + 1.6, wolf.z, c.breathVolume, store);
            tell(c.breathSound, String.format("breathing, the wolf is %.1f b from the player (%s)", distance, main));
        }
        if (nextCreakNanos == 0) nextCreakNanos = now + between(c.creakMinSeconds, c.creakMaxSeconds);
        if (now >= nextCreakNanos) {
            nextCreakNanos = now + between(c.creakMinSeconds, c.creakMaxSeconds);
            double angle = ThreadLocalRandom.current().nextDouble() * Math.PI * 2;
            double r = c.creakMinDistance + ThreadLocalRandom.current().nextDouble()
                    * Math.max(0, c.creakMaxDistance - c.creakMinDistance);
            play(c.creakSound, player.x + Math.sin(angle) * r, player.y + 2, player.z + Math.cos(angle) * r,
                    c.creakVolume, store);
            tell(c.creakSound, String.format("the building creaks %.0f b from the player", r));
        }
    }

    private void tell(String id, String why) {
        Werewolf w = Werewolf.get();
        if (w != null && !id.isBlank() && told.add(id)) w.log("sound: %s, %s", id, why);
    }

    private static Vector3d matchPlayer(Store<EntityStore> store) {
        UUID uuid = Survival.matchPlayer();
        PlayerRef p = uuid == null ? null : Universe.get().getPlayer(uuid);
        Ref<EntityStore> ref = p == null ? null : p.getReference();
        if (ref == null || !ref.isValid() || ref.getStore() != store) return null;
        TransformComponent t = store.getComponent(ref, TransformComponent.getComponentType());
        return t == null ? null : new Vector3d(t.getPosition());
    }

    private static boolean listed(String list, String state) {
        for (String s : list.split(",")) if (s.trim().equals(state)) return true;
        return false;
    }

    private static long between(double min, double max) {
        return (long) ((min + ThreadLocalRandom.current().nextDouble() * Math.max(0, max - min)) * 1e9);
    }

    private void call(WerewolfConfig c, Store<EntityStore> store, Vector3d at, String state) {
        String main = state == null ? "" : state.split("\\.")[0];
        String sounds = switch (main) {
            case "Patrol", "Hunt" -> c.callPatrol;
            case "Search" -> c.callSearch;
            case "Investigate" -> c.callInvestigate;
            case "BackStage" -> c.callBackStage;
            default -> "";
        };
        double volume = switch (main) {
            case "Search" -> c.callSearchVolume;
            case "Investigate" -> c.callInvestigateVolume;
            case "BackStage" -> c.callBackStageVolume;
            default -> c.callPatrolVolume;
        };
        long now = System.nanoTime();
        if (nextCallNanos == 0) nextCallNanos = now + between(c.callMinSeconds, c.callMaxSeconds);
        if (sounds.isBlank() || now < nextCallNanos) return;
        nextCallNanos = now + between(c.callMinSeconds, c.callMaxSeconds);
        String[] ids = sounds.split(",");
        String id = ids[ThreadLocalRandom.current().nextInt(ids.length)].trim();
        play(id, at.x, at.y + 1.6, at.z, volume, store);
        calls++;
        tell(id + "@" + main, String.format("the wolf calls out while in %s (volume %.1f)", main, volume));
    }

    int calls;

    private static void play(String id, double x, double y, double z, Store<EntityStore> store) {
        play(id, x, y, z, 1, store);
    }

    private static void play(String id, double x, double y, double z, double volume, Store<EntityStore> store) {
        if (id == null || id.isBlank()) return;
        int index = SoundEvent.getAssetMap().getIndex(id);
        if (index >= 0) SoundUtil.playSoundEvent3d(index, SoundCategory.SFX, x, y, z, (float) volume, 1f, r -> true, store);
    }
}
