package com.sene.vitor.npcailab.werewolf;

import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SuspicionTest {

    private static final Suspicion.Settings S = new Suspicion.Settings(60, 4, 5, 0.15, 3, 4);

    @Test
    void cluesNearbyShareAPlaceAndFadeWithTheHalfLife() {
        Suspicion s = new Suspicion();
        Suspicion.Place a = s.add(new Vector3d(0, 0, 0), 0.3, "door moved", 0, S);
        Suspicion.Place b = s.add(new Vector3d(2, 0, 0), 0.3, "heard Jump", 0, S);
        assertSame(a, b);
        assertEquals(0.6, a.level(0, 60), 1e-9);
        assertEquals(0.3, a.level(60, 60), 1e-9);
        assertNull(s.strongest(new Vector3d(), 24, 0.5, 60, S));
        assertNotNull(s.strongest(new Vector3d(), 24, 0.25, 60, S));
    }

    @Test
    void leavingASuspiciousPlaceLooksBackMoreTheMoreSuspicious() {
        assertEquals(3, looksWalkingAway(0.9));
        assertEquals(1, looksWalkingAway(0.3));
        assertEquals(0, looksWalkingAway(0.1));
    }

    private static int looksWalkingAway(double level) {
        Suspicion s = new Suspicion();
        s.add(new Vector3d(), level, "test", 0, S);
        int looks = 0;
        for (double x = 0; x < 40; x += 0.5) if (s.lookBack(new Vector3d(x, 0, 0), 0, S) != null) looks++;
        return looks;
    }

    @Test
    void checkingAPlaceCalmsIt() {
        Suspicion s = new Suspicion();
        Suspicion.Place p = s.add(new Vector3d(), 0.8, "key gone", 0, S);
        s.checked(p, 0.25, 0, S);
        assertEquals(0.2, p.level(0, 60), 1e-9);
    }
}
