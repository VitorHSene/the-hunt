package com.sene.vitor.npcailab.werewolf;

import com.sene.vitor.npcailab.werewolf.components.ActionWolfMeter;
import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class KillMathTest {

    @Test
    void meterFillsFasterCloseUp() {
        assertEquals(2.5, ActionWolfMeter.nearFactor(0, 1.5, 24), 1e-9);
        assertEquals(1.5625, ActionWolfMeter.nearFactor(15, 1.5, 24), 1e-9);
        assertEquals(1, ActionWolfMeter.nearFactor(30, 1.5, 24), 1e-9);
        assertEquals(1, ActionWolfMeter.nearFactor(5, 0, 24), 1e-9);
    }

    @Test
    void jumpscareCameraSitsBetweenAndAimsAtTheFace() {
        Vector3d face = new Vector3d(10, 66, 20), player = new Vector3d(10, 65.6, 23);
        WolfJumpscare.Shot s = WolfJumpscare.shot(face, player, 1.1);
        assertEquals(1.1, s.cam().distance(face), 1e-9);
        double dx = face.x - s.cam().x, dz = face.z - s.cam().z, h = Math.hypot(dx, dz);
        assertEquals(dx / h, -Math.sin(s.yaw()), 1e-6);
        assertEquals(dz / h, -Math.cos(s.yaw()), 1e-6);
        assertEquals(Math.atan2(face.y - s.cam().y, h), s.pitch(), 1e-6);
    }
}
