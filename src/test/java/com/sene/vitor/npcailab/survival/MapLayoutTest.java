package com.sene.vitor.npcailab.survival;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MapLayoutTest {

    private static MapLayout mansion() {
        MapLayout m = new MapLayout();
        MapLayout.Region floor = new MapLayout.Region("ground_floor", 0, 60, 0, 40, 66, 40);
        floor.floorNoise = 1.3;
        MapLayout.Region library = new MapLayout.Region("library", 30, 63, 30, 10, 60, 10);
        library.floorNoise = 0.5;
        library.darkness = 0.8;
        m.regions.add(floor);
        m.regions.add(library);
        return m;
    }

    @Test
    void theSmallestRegionWinsSoARoomOverridesItsFloor() {
        MapLayout m = mansion();
        assertEquals("library", m.regionAt(20, 61, 20).name);
        assertEquals("ground_floor", m.regionAt(5, 61, 5).name);
        assertNull(m.regionAt(100, 61, 100));
    }

    @Test
    void cornersAreInclusiveWhateverOrderTheyWereMarkedIn() {
        MapLayout m = mansion();
        assertEquals("library", m.regionAt(10, 60, 10).name);
        assertEquals("library", m.regionAt(30.9, 63.9, 30.9).name);
        assertEquals("ground_floor", m.regionAt(31, 61, 31).name);
    }

    @Test
    void floorNoiseComesFromTheRegionAndIsNeutralOutside() {
        MapLayout m = mansion();
        assertEquals(0.5, m.floorNoiseAt(20, 61, 20));
        assertEquals(1.3, m.floorNoiseAt(5, 61, 5));
        assertEquals(1.0, m.floorNoiseAt(100, 61, 100));
    }

    @Test
    void savesAndLoadsRegionsAndSpots(@TempDir Path dir) {
        MapLayout m = mansion();
        m.spots.add(new MapLayout.Spot("hide", "wardrobe", 12.5, 61, 14.5, 0));
        Path file = dir.resolve("mansion.json");
        m.save(file);
        MapLayout back = MapLayout.load(file);
        assertEquals(2, back.regions.size());
        assertEquals(0.8, back.region("LIBRARY").darkness);
        assertEquals("wardrobe", back.spots("hide").get(0).kind);
        assertTrue(MapLayout.load(dir.resolve("missing.json")).regions.isEmpty());
    }
}
