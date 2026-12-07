package com.sene.vitor.npcailab.werewolf.director;

import com.sene.vitor.npcailab.nav.BlockSnapshot;
import com.sene.vitor.npcailab.nav.Body;
import com.sene.vitor.npcailab.nav.WalkGrid;
import com.sene.vitor.npcailab.werewolf.WerewolfConfig;
import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DirectorTest {

    private static WerewolfConfig config() {
        WerewolfConfig c = new WerewolfConfig();
        c.hintEverySeconds = 10;
        c.hintRadiusCalm = 30;
        c.hintRadiusTense = 8;
        return c;
    }

    @Test
    void menaceRisesWhenCloseAndSeenThenTheWolfTakesABreak() {
        WerewolfConfig c = config();
        Director d = new Director(DirectorHooks.NONE);
        Vector3d player = new Vector3d(0, 0, 0), wolf = new Vector3d(3, 0, 0);
        double t = 0;
        while (d.stage() == Director.Stage.FRONT && t < 60) {
            d.tick(0.5, c, player, wolf, true, null);
            t += 0.5;
        }
        assertEquals(Director.Stage.BACK, d.stage(), "a close chase in view sends it back stage");
        assertTrue(t < 10, "within seconds, took " + t);
        double back = 0;
        while (d.stage() == Director.Stage.BACK && back < c.backStageSeconds + 5) {
            d.tick(0.5, c, player, wolf, true, null);
            back += 0.5;
        }
        assertEquals(Director.Stage.FRONT, d.stage());
        assertEquals(c.backStageSeconds, back, 0.6, "back stage lasts backStageSeconds");
        assertTrue(d.menace() <= c.menaceAfterBreak + 1, "calmer after the break: " + d.menace());
    }

    @Test
    void menaceDecaysWhenTheWolfIsFarAndBlind() {
        WerewolfConfig c = config();
        Director d = new Director(DirectorHooks.NONE);
        for (int i = 0; i < 20; i++) d.tick(0.5, c, new Vector3d(), new Vector3d(1, 0, 0), true, null);
        double high = d.menace();
        for (int i = 0; i < 20; i++) d.tick(0.5, c, new Vector3d(), new Vector3d(100, 0, 0), false, null);
        assertTrue(d.menace() < high, high + " -> " + d.menace());
    }

    @Test
    void hintsAreNearThePlayerButNotOnThemAndCloserWhenTense() {
        WerewolfConfig c = config();
        Director calm = new Director(DirectorHooks.NONE);
        Vector3d player = new Vector3d(50, 10, 50);
        for (int i = 0; i < 21; i++) calm.tick(0.5, c, player, null, false, null);
        Director.Hint h = calm.hint();
        assertNotNull(h);
        double dist = Math.hypot(h.at().x - player.x, h.at().z - player.z);
        assertTrue(dist >= c.hintRadiusCalm / 2 - 1e-9 && dist <= c.hintRadiusCalm + 1e-9, "calm hint at " + dist);

        c.menaceBreak = 1000;
        Director tense = new Director(DirectorHooks.NONE);
        for (int i = 0; i < 400; i++) tense.tick(0.5, c, player, new Vector3d(51, 10, 50), true, null);
        assertTrue(tense.menace() > 90);
        double d2 = Math.hypot(tense.hint().at().x - player.x, tense.hint().at().z - player.z);
        assertTrue(d2 <= c.hintRadiusTense + 3, "tense hint at " + d2);
        assertTrue(tense.hint().id() > 1, "a new hint every hintEverySeconds");
    }

    @Test
    void theBackStageWaitsForTheChaseAndEndsWhenTheWolfsSensesWin() {
        WerewolfConfig c = config();
        Director d = new Director(DirectorHooks.NONE);
        d.setMenace(95);
        String line = d.tick(0.5, c, new Vector3d(), new Vector3d(3, 0, 0), true, null, "the wolf is in Chase", null);
        assertEquals(Director.Stage.FRONT, d.stage());
        assertTrue(line.startsWith("director: back stage refused, the wolf is in Chase"), line);
        d.tick(0.5, c, new Vector3d(), new Vector3d(3, 0, 0), true, null, null, null);
        assertEquals(Director.Stage.BACK, d.stage(), "chase over: now it may go");
        line = d.tick(0.5, c, new Vector3d(), new Vector3d(3, 0, 0), true, null, null, "Rush");
        assertEquals(Director.Stage.FRONT, d.stage());
        assertTrue(line.contains("senses took over (Rush)"), line);
    }

    private static WalkGrid twoRoomsAndAYard() {
        BlockSnapshot s = new BlockSnapshot(new int[]{0, 0, 0, 20, 8, 10});
        for (int x = 0; x <= 20; x++) for (int z = 0; z <= 10; z++) s.set(x, 0, z, true, false);
        for (int x = 0; x <= 12; x++) for (int z = 0; z <= 10; z++) s.set(x, 5, z, true, false);
        for (int z = 0; z <= 10; z++) for (int y = 1; y <= 4; y++) if (z < 4 || z > 6 || y > 3) s.set(6, y, z, true, false);
        for (int z = 4; z <= 6; z++) for (int y = 1; y <= 2; y++) s.set(6, y, z, false, true);
        return WalkGrid.build(s, new Body(0.6, 1.9, 1.6, 1, 4, 16), WalkGrid.Costs.DEFAULT, y -> 0);
    }

    @Test
    void hintsAreAnIndoorAreasEdgeNeverTheOpenYard() {
        WerewolfConfig c = config();
        WalkGrid g = twoRoomsAndAYard();
        Vector3d player = new Vector3d(3.5, 1, 5.5);
        for (int run = 0; run < 30; run++) {
            Director d = new Director(DirectorHooks.NONE);
            String line = null;
            for (int i = 0; i < 21 && line == null; i++) line = d.tick(0.5, c, player, new Vector3d(9.5, 1, 5.5), false, g);
            assertNotNull(line);
            assertTrue(line.contains("search room "), line);
            Director.Hint h = d.hint();
            assertTrue(h.at().x < 13, "hint in the yard: " + line);
            int cell = g.nearest(h.at().x, h.at().y, h.at().z, 1);
            assertTrue(Director.indoors(g, cell));
            long inside = g.edges(cell).stream().filter(e -> g.rooms().regionOf(e.to()) == h.room()).count();
            assertTrue(inside < 4, "on the area's edge: " + line);
        }
    }
}
