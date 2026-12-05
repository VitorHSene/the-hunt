package com.sene.vitor.npcailab.hearing;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HearingTest {

    @Test
    void distanceGainIsFullUntilStartSilentAtMaxLinearBetween() {
        assertEquals(1.0, Hearing.distanceGain(0, 4, 15));
        assertEquals(1.0, Hearing.distanceGain(4, 4, 15));
        assertEquals(0.5, Hearing.distanceGain(9.5, 4, 15), 1e-9);
        assertEquals(0.0, Hearing.distanceGain(15, 4, 15));
        assertEquals(0.0, Hearing.distanceGain(40, 4, 15));
    }
}
