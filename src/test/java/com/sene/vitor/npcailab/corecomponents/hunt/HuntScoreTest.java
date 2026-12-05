package com.sene.vitor.npcailab.corecomponents.hunt;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HuntScoreTest {

    private static final HuntScore.Weights DEFAULTS = new HuntScore.Weights(2, 1, 1, 0.5, 1, 1);

    @Test
    void loneWolfStalksAPlayerWithItsBackTurned() {
        double score = new HuntScore(1, 0, 0, 1, 0, 0).score(DEFAULTS);
        assertEquals(2.5 / 5.5, score, 1e-9);
        assertTrue(score >= 0.45);
    }

    @Test
    void loneWolfGivesUpOnAHealthyPlayerWhoFacesItAndHoldsStill() {
        assertEquals(0, new HuntScore(0, 0, 0, 1, 0, 1).score(DEFAULTS));
    }

    @Test
    void aHurtPlayerFacingAPackIsWorthWaitingFor() {
        double score = new HuntScore(0, 0.5, 2 / 3.0, 1, 0, 0).score(DEFAULTS);
        assertTrue(score > 0.15 && score < 0.45, "hold band, was " + score);
    }
}
