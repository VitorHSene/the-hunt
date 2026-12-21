package com.sene.vitor.npcailab.survival;

import com.hypixel.hytale.component.NonSerialized;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.RemoveReason;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.math.vector.Rotation3f;
import com.hypixel.hytale.protocol.AnimationSlot;
import com.hypixel.hytale.protocol.ColorLight;
import com.hypixel.hytale.protocol.MovementStates;
import com.hypixel.hytale.server.core.HytaleServer;
import com.hypixel.hytale.server.core.asset.type.camera.CameraEffect;
import com.hypixel.hytale.server.core.entity.AnimationUtils;
import com.hypixel.hytale.server.core.entity.Frozen;
import com.hypixel.hytale.server.core.entity.movement.MovementStatesComponent;
import com.hypixel.hytale.server.core.modules.entity.component.DynamicLight;
import com.hypixel.hytale.server.core.modules.entity.component.Invulnerable;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.npc.NPCPlugin;
import com.sene.vitor.npcailab.survival.MapLayout.Spot;
import com.sene.vitor.npcailab.survival.MapLayout.Type;
import com.sene.vitor.npcailab.survival.Match.State;
import org.joml.Vector3d;

import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * The camera intro before a match: the shots, the fades, and a frozen wolf on the actor spot that
 * plays its threat pose and sound cues on time.
 *
 * <p>Every scheduled step carries the token of the intro that queued it. A reset or a new intro
 * bumps the token, so late steps from an old intro do nothing. The match starts when the client
 * reports the sequence finished, or from a fallback timer if that report never arrives.
 */
final class MatchIntro {

    private final SurvivalMode mode;
    private ScheduledFuture<?> fallback;
    private long token;
    private Ref<EntityStore> actor;

    MatchIntro(SurvivalMode mode) {
        this.mode = mode;
    }

    void play(PlayerRef playerRef, PlayerState ps, Spot start) {
        var config = mode.config();
        var layout = mode.layout();
        long token = ++this.token;
        PlayerKit.setVanillaHud(playerRef, "");
        ps.hud.fade(SurvivalHud.MAX_FADE);
        ps.hud.letterbox(config.introLetterbox);
        double seconds = IntroCinematic.play(playerRef, layout.intro,
                () -> mode.onWorld(() -> done(token, "client finished the sequence")));
        ps.hud.fadeTo(0, config.introFadeSeconds, 0.3);
        ps.hud.fadeTo(SurvivalHud.MAX_FADE, config.introFadeSeconds,
                Math.max(0, seconds - IntroCinematic.AFTER_CUT - config.introFadeSeconds));
        mode.log("intro: %d shots, %.1fs, for %s", layout.intro.size(), seconds, playerRef.getUsername());
        stageActor(token, playerRef);
        if (fallback != null) fallback.cancel(false);
        fallback = HytaleServer.get().getTaskScheduler().schedule(() -> mode.onWorld(() -> done(token,
                "fallback timer")),
                (long) ((seconds + config.introFallbackSeconds) * 1000), TimeUnit.MILLISECONDS);
    }

    void cancel() {
        token++;
    }

    void removeActor(Store<EntityStore> store) {
        if (actor != null && actor.isValid()) store.removeEntity(actor, RemoveReason.REMOVE);
        actor = null;
    }

    private void stageActor(long token, PlayerRef viewer) {
        var config = mode.config();
        var layout = mode.layout();
        Spot at = layout.first(Type.actor);
        World w = mode.world();
        if (!config.introWolf || at == null || w == null || layout.intro.size() < 2) return;
        Store<EntityStore> store = w.getEntityStore().getStore();
        removeActor(store);
        var spawned = NPCPlugin.get().spawnNPC(store, config.hunterRole, null, new Vector3d(at.x, at.y, at.z),
                new Rotation3f(0f, at.yaw, 0f));
        if (spawned == null) {
            mode.warn("intro: could not spawn the actor %s", config.hunterRole);
            return;
        }
        actor = spawned.first();
        store.putComponent(actor, Frozen.getComponentType(), Frozen.get());
        store.putComponent(actor, Invulnerable.getComponentType(), Invulnerable.INSTANCE);
        store.putComponent(actor, EntityStore.REGISTRY.getNonSerializedComponentType(), NonSerialized.get());
        if (config.introWolfLight > 0) store.putComponent(actor, DynamicLight.getComponentType(),
                new DynamicLight(new ColorLight(
                (byte) config.introWolfLight, (byte) 15, (byte) 9, (byte) 5)));
        standStill(store, actor);
        double cue = config.introWolfAnimationDelay;
        for (int i = 1; i < layout.intro.size() - 1; i++) cue += Math.max(0.1, layout.intro.get(i).seconds);
        double at0 = cue;
        HytaleServer.get().getTaskScheduler().schedule(() -> mode.onWorld(() -> {
            if (token != this.token || actor == null || !actor.isValid()) return;
            var now = mode.config();
            standStill(actor.getStore(), actor);
            AnimationUtils.playAnimation(actor, AnimationSlot.Action, now.introWolfAnimation, true,
                    actor.getStore());
            Vector3d head = new Vector3d(at.x, at.y + 2, at.z);
            SurvivalFx.sound(actor.getStore(), now.introWolfSound, head);
            CameraEffect shake = now.introWolfShake.isBlank() ? null : CameraEffect.getAssetMap().getAsset(now.introWolfShake);
            if (shake != null) viewer.getPacketHandler().writeNoCache(shake.createCameraShakePacket());
            mode.log("intro: actor plays %s, %s and %s at %.1fs", now.introWolfAnimation, now.introWolfSound,
                    now.introWolfShake, at0);
        }), (long) (cue * 1000), TimeUnit.MILLISECONDS);
        Vector3d voice = new Vector3d(at.x, at.y + 2, at.z);
        for (String cue0 : config.introWolfCues.split(",")) {
            String[] part = cue0.trim().split("@");
            if (part.length != 2 || part[0].isBlank() || !part[1].trim().matches("[0-9]+([.][0-9]+)?")) continue;
            String sound = part[0].trim();
            double delay = Double.parseDouble(part[1].trim());
            HytaleServer.get().getTaskScheduler().schedule(() -> mode.onWorld(() -> {
                if (token != this.token || actor == null || !actor.isValid()) return;
                SurvivalFx.sound(actor.getStore(), sound, voice);
                mode.log("intro: actor cue %s at %.1fs", sound, delay);
            }), (long) (delay * 1000), TimeUnit.MILLISECONDS);
        }
        mode.log("intro: actor %s at %s", config.hunterRole, at.describe());
    }

    private static void standStill(Store<EntityStore> store, Ref<EntityStore> ref) {
        MovementStatesComponent movement = store.getComponent(ref, MovementStatesComponent.getComponentType());
        if (movement == null) return;
        MovementStates idle = new MovementStates();
        idle.idle = true;
        idle.horizontalIdle = true;
        idle.onGround = true;
        movement.setMovementStates(idle);
    }

    private void done(long token, String why) {
        if (token != this.token || mode.match().state() != State.INTRO) return;
        mode.log("intro: done (%s)", why);
        mode.run();
    }
}
