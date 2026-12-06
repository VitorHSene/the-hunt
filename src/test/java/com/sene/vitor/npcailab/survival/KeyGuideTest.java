package com.sene.vitor.npcailab.survival;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class KeyGuideTest {

    private static Set<String> room() {
        Set<String> solid = new HashSet<>();
        for (int x = 0; x <= 20; x++) for (int z = 0; z <= 4; z++) solid.add(x + "," + 0 + "," + z);
        return solid;
    }

    private static KeyGuide.Cells cells(Set<String> solid) {
        return (x, y, z) -> !solid.contains(x + "," + y + "," + z) && y > -5;
    }

    @Test
    void goesAroundAWall() {
        Set<String> s = room();
        for (int z = 0; z <= 3; z++) for (int y = 1; y <= 3; y++) s.add("10," + y + "," + z);
        List<int[]> p = KeyGuide.path(cells(s), new int[]{2, 1, 0}, new int[]{18, 1, 0}, 5000);
        assertNotNull(p);
        assertTrue(p.stream().anyMatch(c -> c[0] == 10 && c[2] == 4), "passes the gap at z=4");
    }

    @Test
    void climbsOneStepAndDropsBack() {
        Set<String> s = room();
        for (int z = 0; z <= 4; z++) s.add("10,1," + z);
        List<int[]> p = KeyGuide.path(cells(s), new int[]{2, 1, 2}, new int[]{18, 1, 2}, 5000);
        assertNotNull(p);
        assertTrue(p.stream().anyMatch(c -> c[0] == 10 && c[1] == 2), "steps onto the block");
    }

    @Test
    void noPathThroughASealedWall() {
        Set<String> s = room();
        for (int z = -1; z <= 5; z++) for (int y = 1; y <= 4; y++) s.add("10," + y + "," + z);
        assertNull(KeyGuide.path(cells(s), new int[]{2, 1, 2}, new int[]{18, 1, 2}, 2000));
    }
}
