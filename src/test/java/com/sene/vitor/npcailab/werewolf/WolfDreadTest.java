package com.sene.vitor.npcailab.werewolf;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WolfDreadTest {

    private final WerewolfConfig c = new WerewolfConfig();

    @Test
    void dreadIsSilentFarAndFullCloseWhileHunting() {
        assertEquals(0, WolfDread.dread(c, 40, "Chase", 0));
        assertEquals(0, WolfDread.dread(c, Double.POSITIVE_INFINITY, "Chase", 1));
        assertEquals(1, WolfDread.dread(c, 3, "Chase", 0));
        assertEquals(0, WolfDread.dread(c, 3, "BackStage", 0));
        assertTrue(WolfDread.dread(c, 10, "Patrol", 0) < WolfDread.dread(c, 10, "Hunt", 0));
        assertTrue(WolfDread.dread(c, 10, "Patrol", 0.8) > WolfDread.dread(c, 10, "Patrol", 0));
        assertEquals(c.fxDreadStateDefault, WolfDread.weight(c.fxDreadStates, "Unknown", c.fxDreadStateDefault));
    }

    @Test
    void vignetteHoldsOnABoundary() {
        assertEquals(0, WolfDread.level(0.1, 0));
        assertEquals(4, WolfDread.level(1, 0));
        assertEquals(2, WolfDread.level(0.6, 2));
        assertEquals(2, WolfDread.level(0.38, 2));
        assertEquals(1, WolfDread.level(0.3, 2));
    }

    @Test
    void heartSpeedsUpWithDread() {
        assertEquals(c.fxHeartSlowSeconds, WolfDread.heartInterval(c, c.fxHeartMinDread), 1e-9);
        assertEquals(c.fxHeartFastSeconds, WolfDread.heartInterval(c, 1), 1e-9);
        assertTrue(WolfDread.heartInterval(c, 0.6) < WolfDread.heartInterval(c, 0.3));
    }

    @Test
    void stepShakeByDistanceBand() {
        String bands = c.fxStepShakes;
        assertEquals("Lab_Werewolf_Step_Heavy", WolfDread.stepShake(bands, 3, false));
        assertEquals("Lab_Werewolf_Step", WolfDread.stepShake(bands, 7, false));
        assertEquals("Lab_Werewolf_Step_Heavy", WolfDread.stepShake(bands, 7, true));
        assertEquals("Lab_Werewolf_Step_Light", WolfDread.stepShake(bands, 12, false));
        assertNull(WolfDread.stepShake(bands, 20, true));
    }
}
