package com.sene.vitor.npcailab.survival;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class NavMapTest {

    @Test
    void bundledA2HasTheStartAndNotTheSky() throws Exception {
        NavMap nav = NavMap.read(NavMapTest.class.getResourceAsStream("/survival/maps/a2.nav.gz"));
        assertTrue(nav.has(83, 4, 53), "start spot 1083 67 353 in prefab coordinates");
        assertFalse(nav.has(83, 60, 53), "open air above the castle");
        assertFalse(nav.has(-5, 4, 53), "outside the box");
    }
}
