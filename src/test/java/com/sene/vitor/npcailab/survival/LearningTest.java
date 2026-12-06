package com.sene.vitor.npcailab.survival;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LearningTest {

    private final SurvivalConfig c = new SurvivalConfig();

    @Test
    void hidingInTheSameKindUnlocksCheckingThatKindOnce() {
        Learning l = new Learning();
        c.hideLearnCount = 2;
        assertNull(l.record("hide:wardrobe", c));
        assertFalse(l.knows("check:wardrobe"));
        assertEquals("check:wardrobe", l.record("hide:wardrobe", c));
        assertTrue(l.knows("check:wardrobe"));
        assertNull(l.record("hide:wardrobe", c), "unlocks are reported once");
        assertEquals(List.of("wardrobe"), l.checkedKinds());
        assertFalse(l.knows("check:chest"), "other kinds stay unknown");
    }

    @Test
    void torchAndLureHaveTheirOwnThresholds() {
        Learning l = new Learning();
        c.torchLearnCount = 3;
        c.lureLearnCount = 1;
        assertEquals("doubtLures", l.record("lure", c));
        assertNull(l.record("torch", c));
        assertNull(l.record("torch", c));
        assertEquals("flankTorch", l.record("torch", c));
        assertEquals(3, l.count("torch"));
    }

    @Test
    void unknownTacticsAreCountedButUnlockNothing() {
        Learning l = new Learning();
        assertNull(l.record("dance", c));
        assertEquals(1, l.count("dance"));
    }
}
