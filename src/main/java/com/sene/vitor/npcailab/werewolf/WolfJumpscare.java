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
import com.hypixel.hytale.server.core.modules.entity.component.ModelComponent;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.SoundUtil;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.sene.vitor.npcailab.survival.Survival;
import org.joml.Vector3d;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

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
        Vector3d eyes = new Vector3d(wolfAt).add(0, ModelComponent.getEyeHeight(wolf, store), 0);
        Vector3d look = new Vector3d(eyes).sub(0, c.jumpscareLookDrop, 0);
        Vector3d toward = new Vector3d(playerAt).add(0, ModelComponent.getEyeHeight(player, store), 0);
        Shot shot = shot(look, toward, c.jumpscareCameraDistance);

        w.dread().stop(uuid, "jumpscare");
        if (c.jumpscareFlashSeconds > 0) Survival.flash(uuid, Survival.Flash.WHITE, c.jumpscareFlashSeconds, false);
        Survival.freeze(uuid, true);
        ServerCameraSettings s = new ServerCameraSettings();
        s.attachedToType = AttachedToType.None;
        s.isFirstPerson = false;
        s.positionType = PositionType.Custom;
        s.position = new Position(shot.cam.x, shot.cam.y, shot.cam.z);
        s.rotationType = RotationType.Custom;
        s.rotation = new Direction(shot.yaw, shot.pitch, 0f);
        s.allowPitchControls = false;
        s.hideHeldItem = true;
        s.displayCursor = false;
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
        w.log("jumpscare: start for %s, wolf %.1f b away, camera %.1f b from its eyes, %s, %.1f s, flash %.2f s, "
                + "shake %s", pr.getUsername(), wolfAt.distance(playerAt),
                c.jumpscareCameraDistance, c.jumpscareAnimation, c.jumpscareSeconds, c.jumpscareFlashSeconds, shake == null ? "none" : c.jumpscareShake);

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

    static Shot shot(Vector3d look, Vector3d toward, double distance) {
        Vector3d dir = new Vector3d(toward).sub(look);
        if (dir.lengthSquared() < 1e-9) dir.set(0, 0, -1);
        Vector3d cam = new Vector3d(dir).normalize(distance).add(look);
        double dx = look.x - cam.x, dy = look.y - cam.y, dz = look.z - cam.z;
        return new Shot(cam, (float) (Math.atan2(dx, dz) + Math.PI), (float) Math.atan2(dy, Math.hypot(dx, dz)));
    }
}
