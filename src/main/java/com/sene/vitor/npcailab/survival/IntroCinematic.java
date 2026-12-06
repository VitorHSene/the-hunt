package com.sene.vitor.npcailab.survival;

import com.hypixel.hytale.math.vector.Rotation3f;
import com.hypixel.hytale.protocol.CameraSequenceFlags;
import com.hypixel.hytale.protocol.EasingType;
import com.hypixel.hytale.server.core.modules.camera.CameraSequenceBuilder;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import org.joml.Vector3d;

import java.util.List;

final class IntroCinematic {

    private static final float CUT = 0.05f;
    private static final float SETTLE = 2.5f;
    private static final float HOLD = 0.5f;

    private IntroCinematic() {}

    static double play(PlayerRef playerRef, List<MapLayout.Shot> shots, Vector3d endEye, float endYaw, Runnable onDone) {
        CameraSequenceBuilder seq = new CameraSequenceBuilder()
                .addFlag(CameraSequenceFlags.HideLocalPlayer)
                .addFlag(CameraSequenceFlags.ReturnToGameplayCameraOnEnd)
                .onComplete(p -> onDone.run());
        double total = 0;
        for (int i = 0; i < shots.size(); i++) {
            MapLayout.Shot s = shots.get(i);
            float seconds = i == 0 ? CUT : (float) Math.max(0.1, s.seconds);
            seq.keyframeLookingAt(new Vector3d(s.x, s.y, s.z), new Vector3d(s.lookX, s.lookY, s.lookZ), seconds, EasingType.SineInOut);
            total += seconds;
        }
        Rotation3f look = new Rotation3f(0f, endYaw, 0f);
        seq.keyframe(new Vector3d(endEye), look, SETTLE, EasingType.SineOut);
        seq.keyframe(new Vector3d(endEye), look, HOLD, EasingType.Linear);
        seq.sendTo(playerRef);
        return total + SETTLE + HOLD;
    }
}
