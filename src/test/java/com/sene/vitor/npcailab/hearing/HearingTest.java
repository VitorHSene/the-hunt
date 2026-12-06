package com.sene.vitor.npcailab.hearing;

import com.sene.vitor.npcailab.survival.MapLayout;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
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

    @Test
    void aRegionsFloorScalesHowFarAFootstepCarries() {
        MapLayout map = new MapLayout();
        MapLayout.Region carpet = new MapLayout.Region("library", 0, 0, 0, 10, 5, 10);
        carpet.floorNoise = 0.5;
        MapLayout.Region wood = new MapLayout.Region("hall", 20, 0, 0, 30, 5, 10);
        wood.floorNoise = 1.5;
        map.regions.add(carpet);
        map.regions.add(wood);
        double walk = 6, start = 2;
        assertEquals(0.0, Hearing.distanceGain(4, start, walk * map.floorNoiseAt(5, 1, 5)));
        double bare = Hearing.distanceGain(4, start, walk * map.floorNoiseAt(100, 1, 100));
        double creaky = Hearing.distanceGain(4, start, walk * map.floorNoiseAt(25, 1, 5));
        assertTrue(creaky > bare && bare > 0);
    }
}
