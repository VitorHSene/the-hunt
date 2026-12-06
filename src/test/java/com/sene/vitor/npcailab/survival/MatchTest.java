package com.sene.vitor.npcailab.survival;

import com.sene.vitor.npcailab.survival.MapLayout.Spot;
import com.sene.vitor.npcailab.survival.MapLayout.Type;
import com.sene.vitor.npcailab.survival.Match.Outcome;
import com.sene.vitor.npcailab.survival.Match.State;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class MatchTest {

    private static Spot key(String floor, double x) {
        return new Spot(Type.key, floor, x, 64, 0);
    }

    private final UUID alice = UUID.randomUUID(), bob = UUID.randomUUID();

    @Test
    void walksLobbyIntroRunningEndedAndBack() {
        Match m = new Match();
        assertEquals(State.LOBBY, m.state());
        assertFalse(m.run(), "cannot run from the lobby");
        assertTrue(m.begin(alice, List.of(key("f2", 1), key("ground", 2))));
        assertEquals(State.INTRO, m.state());
        assertFalse(m.begin(bob, List.of()), "one match at a time");
        assertTrue(m.run());
        assertEquals(State.RUNNING, m.state());
        assertTrue(m.end(Outcome.CAUGHT));
        assertFalse(m.end(Outcome.ESCAPED), "only the first ending counts");
        assertEquals(Outcome.CAUGHT, m.outcome());
        assertEquals(alice, m.reset());
        assertEquals(State.LOBBY, m.state());
        assertNull(m.player());
    }

    @Test
    void doorOpensOnlyWithEveryKey() {
        Spot a = key("f2", 1), b = key("ground", 2), stray = key("attic", 3);
        Match m = new Match();
        m.begin(alice, List.of(a, b));
        assertFalse(m.pickKey(a), "no picking during the intro");
        m.run();
        assertFalse(m.doorUnlocked());
        assertTrue(m.pickKey(a));
        assertFalse(m.pickKey(a), "the same key twice");
        assertFalse(m.pickKey(stray), "a candidate that was not chosen");
        assertFalse(m.doorUnlocked());
        assertTrue(m.pickKey(b));
        assertTrue(m.doorUnlocked());
        assertEquals(List.of(), m.remainingKeys());
    }

    @Test
    void keysComeFromDifferentFloorsWhenThereAreEnough() {
        List<Spot> candidates = List.of(key("ground", 1), key("ground", 2), key("ground", 3), key("f2", 4), key("attic", 5));
        for (int seed = 0; seed < 50; seed++) {
            List<Spot> chosen = Match.chooseKeys(candidates, 2, new Random(seed));
            assertEquals(2, chosen.size());
            assertEquals(2, chosen.stream().map(s -> s.kind).collect(Collectors.toSet()).size(), "seed " + seed);
        }
    }

    @Test
    void keysFallBackToOneFloorAndNeverRepeat() {
        List<Spot> oneFloor = List.of(key("ground", 1), key("ground", 2), key("ground", 3));
        List<Spot> chosen = Match.chooseKeys(oneFloor, 2, new Random(1));
        assertEquals(2, new HashSet<>(chosen).size());
        assertEquals(1, Match.chooseKeys(List.of(key("f2", 1)), 2, new Random(1)).size());
    }

    @Test
    void queueKeepsOrderAndSkipsThePlayer() {
        Match m = new Match();
        m.begin(alice, List.of());
        assertEquals(0, m.enqueue(alice));
        assertEquals(1, m.enqueue(bob));
        assertEquals(1, m.enqueue(bob), "queueing twice keeps the place");
        assertEquals(bob, m.nextInQueue());
        m.reset();
        assertTrue(m.begin(bob, List.of()));
        assertEquals(0, m.queued(), "starting removes you from the queue");
    }
}
