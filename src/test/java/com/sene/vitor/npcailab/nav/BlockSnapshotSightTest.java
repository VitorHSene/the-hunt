package com.sene.vitor.npcailab.nav;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BlockSnapshotSightTest {

    private static BlockSnapshot room() {
        return new BlockSnapshot(new int[]{0, 0, 0, 20, 5, 20});
    }

    @Test
    void openRoomIsClear() {
        assertTrue(room().clearLine(2.5, 2.2, 2.5, 12.5, 1.0, 9.5, true));
    }

    @Test
    void wallBlocks() {
        BlockSnapshot s = room();
        for (int y = 0; y <= 5; y++) for (int z = 0; z <= 20; z++) s.set(7, y, z, true, false);
        assertFalse(s.clearLine(2.5, 2.2, 2.5, 12.5, 1.0, 2.5, true));
    }

    @Test
    void doorBlocksOnlyWhenAsked() {
        BlockSnapshot s = room();
        s.set(7, 1, 2, false, true);
        s.set(7, 2, 2, false, true);
        assertFalse(s.clearLine(2.5, 2.2, 2.5, 12.5, 1.8, 2.5, true));
        assertTrue(s.clearLine(2.5, 2.2, 2.5, 12.5, 1.8, 2.5, false));
    }

    @Test
    void targetStandingInAWallCornerIsStillSeen() {
        BlockSnapshot s = room();
        s.set(12, 1, 3, true, false);
        assertTrue(s.clearLine(2.5, 2.2, 2.5, 12.2, 1.0, 2.5, true), "the end cell itself is skipped");
    }
}
