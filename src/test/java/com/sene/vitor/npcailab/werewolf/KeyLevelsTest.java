package com.sene.vitor.npcailab.werewolf;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class KeyLevelsTest {

    @Test
    void picksTheValueForTheKeysFound() {
        assertEquals(0, WerewolfConfig.byKeys("0,2,3,4", 0));
        assertEquals(3, WerewolfConfig.byKeys("0,2,3,4", 2));
        assertEquals(1.5, WerewolfConfig.byKeys("1, 1, 1.3, 1.5", 3));
    }

    @Test
    void moreKeysThanValuesUsesTheLast() {
        assertEquals(4, WerewolfConfig.byKeys("0,2,3,4", 7));
        assertEquals(2, WerewolfConfig.byKeys("2", 1));
    }
}
