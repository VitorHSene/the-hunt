package com.sene.vitor.npcailab.werewolf;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.AnimationSlot;
import com.hypixel.hytale.protocol.AttachedToType;
import com.hypixel.hytale.protocol.ClientCameraView;
import com.hypixel.hytale.protocol.Direction;
import com.hypixel.hytale.protocol.Position;
import com.hypixel.hytale.protocol.PositionType;
import com.hypixel.hytale.protocol.RotationType;
import com.hypixel.hytale.protocol.ServerCameraSettings;
import com.hypixel.hytale.protocol.SoundCategory;
import com.hypixel.hytale.protocol.packets.camera.SetServerCamera;
import com.hypixel.hytale.server.core.HytaleServer;
import com.hypixel.hytale.server.core.asset.type.camera.CameraEffect;
import com.hypixel.hytale.server.core.asset.type.soundevent.config.SoundEvent;
import com.hypixel.hytale.server.core.entity.AnimationUtils;
import com.hypixel.hytale.server.core.entity.entities.player.CameraManager;
import com.hypixel.hytale.server.core.modules.entity.component.HeadRotation;
import com.hypixel.hytale.server.core.modules.entity.component.ModelComponent;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.SoundUtil;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.npc.components.NPCComponent;
import com.sene.vitor.npcailab.survival.Survival;
import org.joml.Vector3d;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * The catch scene: the wolf is pulled in front of the player, the camera locks onto its face and the
 * player is frozen.
 * If the wolf or the player is missing the callback runs at once, so a catch always ends the match. A
 * per-player guard stops two jumpscares overlapping.
 */
final class WolfJumpscare {

    private static final Set<UUID> ACTIVE = ConcurrentHashMap.newKeySet();

    private WolfJumpscare() {}

    static boolean active(UUID player) {
        return player != null && ACTIVE.contains(player);
    }

    static boolean play(Werewolf w, Store<EntityStore> store, Ref<EntityStore> wolf, Ref<EntityStore> player,
            Runnable then) {
        PlayerRef pr = player == null || !player.isValid() ? null : store.getComponent(player,
                PlayerRef.getComponentType());
        Vector3d wolfAt = wolf == null || !wolf.isValid() ? null : Werewolf.position(store,
                wolf), playerAt = pr == null ? null : Werewolf.position(store, player);
        if (pr == null || wolfAt == null || playerAt == null) {
            then.run();
            return false;
        }
        UUID uuid = pr.getUuid();
        if (!ACTIVE.add(uuid)) return true;
        WerewolfConfig c = w.config();
        double eyeHeight = ModelComponent.getEyeHeight(player, store);
        Vector3d eye = new Vector3d(playerAt).add(0, eyeHeight, 0);
        Vector3d wolfStand = inFrontOf(playerAt, wolfAt, c.jumpscareWolfDistance);
        faceWolf(store, wolf, wolfStand, playerAt);
        Vector3d face = new Vector3d(wolfStand).add(0, c.jumpscareFaceHeight, 0);
        Shot shot = aim(eye, face);

        w.dread().stop(uuid, "jumpscare");
        if (c.jumpscareFlashSeconds > 0) Survival.flash(uuid, Survival.Flash.WHITE, c.jumpscareFlashSeconds, false);
        Survival.freeze(uuid, true);
        ServerCameraSettings s = new ServerCameraSettings();
        s.attachedToType = AttachedToType.LocalPlayer;
        s.isFirstPerson = true;
        s.positionType = PositionType.AttachedToPlusOffset;
        s.positionOffset = new Position(0, eyeHeight, 0);
        s.rotationType = RotationType.Custom;
        s.rotation = new Direction(shot.yaw, shot.pitch, 0f);
        s.allowPitchControls = false;
        s.hideHeldItem = true;
        s.displayCursor = false;
        s.skipCharacterPhysics = false;
        pr.getPacketHandler().writeNoCache(new SetServerCamera(ClientCameraView.Custom, true, s));

        if (!c.jumpscareAnimation.isBlank()) AnimationUtils.playAnimation(wolf, AnimationSlot.Action,
                c.jumpscareAnimation, true, store);
        for (String id : c.jumpscareSound.split(",")) {
            int index = id.isBlank() ? -1 : SoundEvent.getAssetMap().getIndex(id.trim());
            if (index >= 0) SoundUtil.playSoundEvent2dToPlayer(pr, index, SoundCategory.SFX,
                    (float) c.jumpscareVolume, 1f);
            else if (!id.isBlank()) w.warn("jumpscare: no sound event %s", id.trim());
        }
        CameraEffect shake = c.jumpscareShake.isBlank() ? null : CameraEffect.getAssetMap().getAsset(c.jumpscareShake);
        if (shake != null) pr.getPacketHandler().writeNoCache(c.jumpscareShakeIntensity > 0 ? shake.createCameraShakePacket((float) c.jumpscareShakeIntensity) : shake.createCameraShakePacket());
        else if (!c.jumpscareShake.isBlank()) w.warn("jumpscare: no camera effect %s", c.jumpscareShake);
        w.log("jumpscare: start for %s, wolf was %.1f b away, pulled to %.1f %.1f %.1f (%.1f b), camera at the eye %.1f %.1f %.1f "
                + "yaw %.0f pitch %.0f toward the face %.1f %.1f %.1f, %s, %.1f s, shake %s", pr.getUsername(),
                wolfAt.distance(playerAt), wolfStand.x, wolfStand.y, wolfStand.z, flat(wolfStand, playerAt), eye.x, eye.y,
                eye.z, Math.toDegrees(shot.yaw), Math.toDegrees(shot.pitch), face.x, face.y, face.z,
                c.jumpscareAnimation, c.jumpscareSeconds, shake == null ? "none" : c.jumpscareShake);

        World world = store.getExternalData().getWorld();
        long fadeAt = (long) (Math.max(0, c.jumpscareSeconds - c.jumpscareFadeSeconds) * 1000);
        HytaleServer.get().getTaskScheduler().schedule(() -> world.execute(() -> Survival.fadeOut(uuid,
                c.jumpscareFadeSeconds)), fadeAt, TimeUnit.MILLISECONDS);
        HytaleServer.get().getTaskScheduler().schedule(() -> world.execute(() -> {
            ACTIVE.remove(uuid);
            Ref<EntityStore> ref = pr.getReference();
            if (ref != null && ref.isValid()) {
                CameraManager camera = ref.getStore().getComponent(ref, CameraManager.getComponentType());
                if (camera != null) camera.resetCamera(pr);
                Survival.freeze(uuid, false);
            }
            w.log("jumpscare: end for %s", pr.getUsername());
            then.run();
        }), (long) (c.jumpscareSeconds * 1000), TimeUnit.MILLISECONDS);
        return true;
    }

    record Shot(Vector3d cam, float yaw, float pitch) {}

    static Shot aim(Vector3d cam, Vector3d look) {
        double dx = look.x - cam.x, dy = look.y - cam.y, dz = look.z - cam.z;
        return new Shot(cam, yawToward(dx, dz), (float) Math.atan2(dy, Math.hypot(dx, dz)));
    }

    static float yawToward(double dx, double dz) {
        return (float) (Math.atan2(dx, dz) + Math.PI);
    }

    static Vector3d inFrontOf(Vector3d player, Vector3d wolf, double distance) {
        double dx = wolf.x - player.x, dz = wolf.z - player.z, h = Math.hypot(dx, dz);
        if (h < 1e-6) {
            dx = 0;
            dz = 1;
            h = 1;
        }
        return new Vector3d(player.x + dx / h * distance, player.y, player.z + dz / h * distance);
    }

    private static double flat(Vector3d a, Vector3d b) {
        return Math.hypot(a.x - b.x, a.z - b.z);
    }

    private static void faceWolf(Store<EntityStore> store, Ref<EntityStore> wolf, Vector3d at, Vector3d player) {
        NPCComponent npc = store.getComponent(wolf, NPCComponent.getComponentType());
        if (npc != null) npc.moveTo(wolf, at.x, at.y, at.z, store);
        float yaw = yawToward(player.x - at.x, player.z - at.z);
        TransformComponent body = store.getComponent(wolf, TransformComponent.getComponentType());
        if (body != null) body.getRotation().setYaw(yaw);
        HeadRotation head = store.getComponent(wolf, HeadRotation.getComponentType());
        if (head != null) {
            head.getRotation().setYaw(yaw);
            head.getRotation().setPitch(0f);
        }
    }
}
