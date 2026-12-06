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
    private static final float HOLD = 1.0f;
    static final float AFTER_CUT = CUT + 0.4f;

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
        MapLayout.Shot last = shots.get(shots.size() - 1);
        seq.keyframeLookingAt(new Vector3d(last.x, last.y, last.z), new Vector3d(last.lookX, last.lookY, last.lookZ), HOLD, EasingType.Linear);
        Rotation3f look = new Rotation3f(0f, endYaw, 0f);
        seq.keyframe(new Vector3d(endEye), look, CUT, EasingType.Linear);
        seq.keyframe(new Vector3d(endEye), look, 0.4f, EasingType.Linear);
        seq.sendTo(playerRef);
        return total + HOLD + AFTER_CUT;
    }
}
