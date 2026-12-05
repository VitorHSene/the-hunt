package com.sene.vitor.npcailab.config;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SensesConfigTest {

    @Test
    void globsMatchItemAndBlockIds() {
        assertTrue(SensesConfig.matchesAny("Food_Wildmeat_Raw", "*meat*"));
        assertTrue(SensesConfig.matchesAny("Furniture_Campfire", "*Campfire*,*Fire*"));
        assertFalse(SensesConfig.matchesAny("Rock_Stone", "*meat*"));
        assertFalse(SensesConfig.matchesAny("Food_Wildmeat_Raw", ""));
        assertTrue(SensesConfig.matchesAny("a.b(c)", "a.b(c)"));
    }
}
