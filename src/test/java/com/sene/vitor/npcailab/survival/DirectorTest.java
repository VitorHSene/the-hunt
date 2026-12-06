package com.sene.vitor.npcailab.survival;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DirectorTest {

    private final SurvivalConfig c = new SurvivalConfig();

    @Test
    void tensionRisesWithProximityAndSightAndDecaysWhenCalm() {
        Director d = new Director();
        d.update(1, 0, false, c);
        assertEquals(c.proximityGain, d.tension(), 1e-9);
        d.update(1, 0, true, c);
        assertEquals(2 * c.proximityGain + c.sightGain, d.tension(), 1e-9);
        double before = d.tension();
        d.update(1, c.proximityRange + 5, false, c);
        assertEquals(before - c.calmDecay, d.tension(), 1e-9);
    }

    @Test
    void tensionStaysBetweenZeroAndOne() {
        Director d = new Director();
        for (int i = 0; i < 100; i++) d.update(1, 0, true, c);
        assertEquals(1, d.tension(), 1e-9);
        for (int i = 0; i < 100; i++) d.update(1, 999, false, c);
        assertEquals(0, d.tension(), 1e-9);
    }

    @Test
    void highTensionForTooLongSendsTheWerewolfAwayThenComesBack() {
        Director d = new Director();
        List<String> events = List.of();
        for (int i = 0; i < 200 && d.phase() == Director.Phase.NORMAL; i++) events = d.update(1, 0, true, c);
        assertEquals(Director.Phase.BREATHER, d.phase());
        assertTrue(events.get(0).startsWith("breather"));
        assertTrue(d.hintDue(c), "a phase change asks for a new hint at once");
        for (int i = 0; i < c.breatherSeconds + 1; i++) d.update(1, 999, false, c);
        assertEquals(Director.Phase.NORMAL, d.phase());
    }

    @Test
    void calmForTooLongBringsTheWerewolfClose() {
        Director d = new Director();
        for (int i = 0; i < c.calmSeconds + 1; i++) d.update(1, 999, false, c);
        assertEquals(Director.Phase.PRESSURE, d.phase());
    }

    @Test
    void pressureEndsAsSoonAsTensionIsHigh() {
        Director d = new Director();
        for (int i = 0; i < c.calmSeconds + 1; i++) d.update(1, 999, false, c);
        for (int i = 0; i < 20 && d.phase() == Director.Phase.PRESSURE; i++) d.update(1, 0, true, c);
        assertEquals(Director.Phase.NORMAL, d.phase());
    }

    @Test
    void hintsComeEveryFewSeconds() {
        Director d = new Director();
        assertTrue(d.hintDue(c));
        d.hinted();
        d.update(c.hintEverySeconds - 1, 999, false, c);
        assertFalse(d.hintDue(c));
        d.update(1, 999, false, c);
        assertTrue(d.hintDue(c));
    }

    @Test
    void hintIsFuzzyNearThePlayerNearestUnderPressureAndFarOnABreather() {
        MapLayout.Spot near = new MapLayout.Spot("point", "", 3, 0, 0, 0);
        MapLayout.Spot mid = new MapLayout.Spot("point", "", 8, 0, 0, 0);
        MapLayout.Spot far = new MapLayout.Spot("point", "", 60, 0, 0, 0);
        List<MapLayout.Spot> spots = List.of(near, mid, far);
        Random random = new Random(1);
        for (int i = 0; i < 20; i++) {
            MapLayout.Spot hint = Director.pickHint(Director.Phase.NORMAL, 0, 0, 0, spots, null, 10, random);
            assertTrue(hint == near || hint == mid, "normal hints stay within the fuzz");
        }
        assertSame(near, Director.pickHint(Director.Phase.PRESSURE, 0, 0, 0, spots, null, 10, random));
        assertSame(far, Director.pickHint(Director.Phase.BREATHER, 0, 0, 0, spots, null, 10, random));
        MapLayout.Spot den = new MapLayout.Spot("den", "", 5, 0, 5, 0);
        assertSame(den, Director.pickHint(Director.Phase.BREATHER, 0, 0, 0, spots, den, 10, random));
        assertSame(far, Director.pickHint(Director.Phase.NORMAL, 100, 0, 0, spots, null, 10, random), "no spot in fuzz: the nearest");
    }
}
