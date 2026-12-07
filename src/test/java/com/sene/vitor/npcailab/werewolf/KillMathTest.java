package com.sene.vitor.npcailab.werewolf;

import com.sene.vitor.npcailab.werewolf.components.ActionWolfMeter;
import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KillMathTest {

    @Test
    void meterFillsFasterCloseUp() {
        assertEquals(2.5, ActionWolfMeter.nearFactor(0, 1.5, 24), 1e-9);
        assertEquals(1.5625, ActionWolfMeter.nearFactor(15, 1.5, 24), 1e-9);
        assertEquals(1, ActionWolfMeter.nearFactor(30, 1.5, 24), 1e-9);
        assertEquals(1, ActionWolfMeter.nearFactor(5, 0, 24), 1e-9);
    }

    @Test
    void jumpscareLooksFromTheEyeAtTheFace() {
        Vector3d player = new Vector3d(10, 64, 23), wolf = new Vector3d(10, 64, 15);
        Vector3d stand = WolfJumpscare.inFrontOf(player, wolf, 1.6);
        assertEquals(10, stand.x, 1e-9);
        assertEquals(21.4, stand.z, 1e-9);
        Vector3d eye = new Vector3d(player).add(0, 1.6, 0), face = new Vector3d(stand).add(0, 2.3, 0);
        WolfJumpscare.Shot s = WolfJumpscare.aim(eye, face);
        double dx = face.x - eye.x, dz = face.z - eye.z, h = Math.hypot(dx, dz);
        assertEquals(dx / h, -Math.sin(s.yaw()), 1e-6);
        assertEquals(dz / h, -Math.cos(s.yaw()), 1e-6);
        assertEquals(Math.atan2(face.y - eye.y, h), s.pitch(), 1e-6);
        assertTrue(s.pitch() > 0);
    }
}
