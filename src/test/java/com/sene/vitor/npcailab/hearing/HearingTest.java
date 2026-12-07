package com.sene.vitor.npcailab.hearing;

import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HearingTest {

    @Test
    void distanceGainIsFullUntilStartSilentAtMaxLinearBetween() {
        assertEquals(1.0, Hearing.distanceGain(0, 4, 15));
        assertEquals(1.0, Hearing.distanceGain(4, 4, 15));
        assertEquals(0.5, Hearing.distanceGain(9.5, 4, 15), 1e-9);
        assertEquals(0.0, Hearing.distanceGain(15, 4, 15));
        assertEquals(0.0, Hearing.distanceGain(40, 4, 15));
    }

    private static final double STONE = 0.4, SLAB = Hearing.blockMuffle(STONE, 0.5, 0.9, 0.3);

    private static double heard(Hearing.Muffles m) {
        Vector3d noise = new Vector3d(0.5, 0.1, 0.5), ear = new Vector3d(6.5, 1.5, 0.5);
        return Math.max(Hearing.wallGain(m, Hearing.above(noise, 0.4), ear), Hearing.wallGain(m, Hearing.above(noise, 1.4), ear));
    }

    @Test
    void aSlabOnTheFloorBarelyMufflesAWallDoes() {
        Hearing.Muffles slab = (x, y, z) -> x == 3 && y == 0 && z == 0 ? SLAB : 0;
        Hearing.Muffles wall = (x, y, z) -> x == 3 && y >= 0 && y <= 3 && z == 0 ? STONE : 0;
        Hearing.Muffles twoWalls = (x, y, z) -> (x == 2 || x == 4) && y >= 0 && y <= 3 && z == 0 ? STONE : 0;

        assertTrue(SLAB < 0.1, "a slab muffles little: " + SLAB);
        assertEquals(1.0, heard(slab), 1e-9, "the high ray passes over the slab");
        assertTrue(Hearing.wallGain((x, y, z) -> x == 3 && y == 0 && z == 0 ? STONE : 0, new Vector3d(0.5, 0.1, 0.5), new Vector3d(6.5, 1.5, 0.5)) < 0.7);

        double one = heard(wall), two = heard(twoWalls);
        assertTrue(one <= 0.6 && one >= 0.3, "one wall: " + one);
        assertTrue(two < one * 0.7, "two walls fainter: " + two);
    }

    @Test
    void aNewerNoiseReplacesTheHeldOneUnlessALouderOneIsVeryFresh() {
        NoiseMemory.Heard loud = new NoiseMemory.Heard("Jump", new Vector3d(), 0, 0.8, 1000);
        NoiseMemory.Heard faintSoon = new NoiseMemory.Heard("Walk", new Vector3d(), 0, 0.3, 1500);
        NoiseMemory.Heard faintLater = new NoiseMemory.Heard("Walk", new Vector3d(), 0, 0.3, 2500);
        assertTrue(NoiseMemory.keepOld(loud, faintSoon, 1500, 8, 1));
        assertFalse(NoiseMemory.keepOld(loud, faintLater, 2500, 8, 1));
        assertFalse(NoiseMemory.keepOld(faintSoon, loud, 1500, 8, 1));
    }
}
