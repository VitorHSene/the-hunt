package com.sene.vitor.npcailab.survival;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.AttachedToType;
import com.hypixel.hytale.protocol.ClientCameraView;
import com.hypixel.hytale.protocol.Direction;
import com.hypixel.hytale.protocol.MovementStates;
import com.hypixel.hytale.protocol.Position;
import com.hypixel.hytale.protocol.PositionType;
import com.hypixel.hytale.protocol.RotationType;
import com.hypixel.hytale.protocol.ServerCameraSettings;
import com.hypixel.hytale.protocol.packets.camera.SetServerCamera;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.entity.entities.player.CameraManager;
import com.hypixel.hytale.server.core.entity.movement.MovementStatesComponent;
import com.hypixel.hytale.server.core.modules.entity.component.HeadRotation;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.sene.vitor.npcailab.survival.MapLayout.Spot;
import org.joml.Vector3d;

import java.util.Map;
import java.util.UUID;

/**
 * Puts the player into a hiding spot and takes them out: teleport in, lock movement, fixed peek
 * camera.
 * While hidden a drifting player is snapped back, and coming out returns them to where they stood.
 */
final class Hiding {

    private final SurvivalMode mode;

    Hiding(SurvivalMode mode) {
        this.mode = mode;
    }

    void hide(Store<EntityStore> store, Ref<EntityStore> ref, World w, PlayerRef playerRef,
            PlayerState ps, Spot spot) {
        UUID uuid = playerRef.getUuid();
        for (Map.Entry<UUID, PlayerState> e : mode.playerStates()) {
            if (spot.equals(e.getValue().hiddenIn)) {
                playerRef.sendMessage(Message.raw("Someone is already hiding there."));
                return;
            }
        }
        Vector3d pos = SurvivalFx.position(store, ref);
        HeadRotation head = store.getComponent(ref, HeadRotation.getComponentType());
        ps.hideFrom = pos;
        ps.hideFromYaw = head == null ? 0f : head.getRotation().yaw();
        ps.hiddenIn = spot;
        Vector3d body = hideBody(spot);
        SurvivalFx.teleport(store, ref, w, body.x, body.y, body.z, spot.yaw, 0f);
        PlayerKit.lockMovement(store, ref, playerRef, true);
        Player player = store.getComponent(ref, Player.getComponentType());
        if (player != null) player.executeBlockDamage = false;
        peekCamera(playerRef, spot);
        if (ps.hud != null) ps.hud.hint("Hidden in the " + spot.kind + ".  Jump or crouch to come out.");
        mode.log("hide: %s hides in the %s at %s", playerRef.getUsername(), spot.kind, spot.describe());
        SurvivalEvents.fire(new SurvivalEvents.HideEvent(uuid, spot, true));
    }

    void holdHidden(Store<EntityStore> store, Ref<EntityStore> ref, World w, UUID uuid, PlayerState ps,
            Vector3d pos) {
        MovementStatesComponent movement = store.getComponent(ref, MovementStatesComponent.getComponentType());
        MovementStates ms = movement == null ? null : movement.getMovementStates();
        if (mode.config().hideLeaveOnJump && ms != null && ms.jumping) {
            unhide(uuid, "jump");
            return;
        }
        Spot s = ps.hiddenIn;
        Vector3d body = hideBody(s);
        if (Math.hypot(pos.x - body.x, pos.z - body.z) > mode.config().hideDrift || Math.abs(pos.y - body.y) > 1.5) {
            SurvivalFx.teleport(store, ref, w, body.x, body.y, body.z, s.yaw, 0f);
        }
    }

    void unhide(UUID uuid, String why) {
        if (uuid == null) return;
        PlayerState ps = mode.existingState(uuid);
        if (ps == null || ps.hiddenIn == null) return;
        Spot spot = ps.hiddenIn;
        ps.hiddenIn = null;
        PlayerRef playerRef = Universe.get().getPlayer(uuid);
        World w = mode.world();
        Ref<EntityStore> ref = playerRef == null ? null : playerRef.getReference();
        if (ref != null && ref.isValid() && w != null) {
            Store<EntityStore> store = w.getEntityStore().getStore();
            PlayerKit.lockMovement(store, ref, playerRef, false);
            Player player = store.getComponent(ref, Player.getComponentType());
            if (player != null) player.executeBlockDamage = true;
            CameraManager camera = store.getComponent(ref, CameraManager.getComponentType());
            if (camera != null) camera.resetCamera(playerRef);
            if (ps.hideFrom != null) SurvivalFx.teleport(store, ref, w, ps.hideFrom.x, ps.hideFrom.y, ps.hideFrom.z,
                    ps.hideFromYaw, 0f);
            if (ps.hud != null) ps.hud.hint("");
        }
        mode.log("hide: %s left the %s (%s)", uuid, spot.kind, why);
        SurvivalEvents.fire(new SurvivalEvents.HideEvent(uuid, spot, false));
    }

    Vector3d hideBody(Spot spot) {
        return new Vector3d(spot.x - Math.sin(spot.yaw) * mode.config().hidePeekForward, spot.y,
                spot.z - Math.cos(spot.yaw) * mode.config().hidePeekForward);
    }

    void peekCamera(PlayerRef playerRef, Spot spot) {
        double peek = spot.low() ? mode.config().hidePeekLow : mode.config().hidePeekHigh;
        ServerCameraSettings s = new ServerCameraSettings();
        s.attachedToType = AttachedToType.LocalPlayer;
        s.isFirstPerson = true;
        s.positionType = PositionType.AttachedToPlusOffset;
        s.positionOffset = new Position(0, peek, 0);
        s.rotationType = RotationType.Custom;
        s.rotation = new Direction(spot.yaw, (float) Math.toRadians(mode.config().hidePeekPitchDegrees), 0f);
        s.allowPitchControls = false;
        s.hideHeldItem = true;
        s.positionLerpSpeed = 0.3f;
        s.rotationLerpSpeed = 0.3f;
        s.displayCursor = false;
        s.skipCharacterPhysics = false;
        playerRef.getPacketHandler().writeNoCache(new SetServerCamera(ClientCameraView.Custom, true, s));
    }
}
