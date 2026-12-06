package com.sene.vitor.npcailab.survival;

import com.sene.vitor.npcailab.survival.Directive.Mode;
import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WerewolfBrainTest {

    private final SurvivalConfig c = new SurvivalConfig();
    private final MapLayout.Spot wardrobe = new MapLayout.Spot("hide", "wardrobe", 0, 0, 1, 0);

    private static final class P {
        double now, wolfX = 20;
        boolean sees, running, hidden, torch, behind, breather;
        MapLayout.Spot hideSpot, hint;
        double hideScentAge = Double.MAX_VALUE;
        List<Vector3d> braziers = List.of();
        String heardKind;
        Vector3d heardAt, scent;
        double heardVolume;
        List<MapLayout.Spot> hides = List.of();

        WerewolfBrain.Perception build() {
            return new WerewolfBrain.Perception(now, new Vector3d(wolfX, 0, 0), new Vector3d(0, 0, 0), sees, running,
                    hidden, hideSpot, hideScentAge, torch, behind, braziers, heardKind, heardAt, heardVolume, scent,
                    hint, hint, hides, breather);
        }
    }

    @Test
    void seenFromAfarItStalksThenCommits() {
        WerewolfBrain brain = new WerewolfBrain(new Learning());
        P p = new P();
        p.sees = true;
        assertEquals(Mode.Stalk, brain.think(p.build(), c).mode());
        p.now = c.stalkSeconds + 0.1;
        assertEquals(Mode.Chase, brain.think(p.build(), c).mode());
    }

    @Test
    void closeOrRunningPlayersAreChasedAtOnce() {
        P p = new P();
        p.sees = true;
        p.wolfX = c.commitDistance - 1;
        assertEquals(Mode.Chase, new WerewolfBrain(new Learning()).think(p.build(), c).mode());
        p.wolfX = 20;
        p.running = true;
        assertEquals(Mode.Chase, new WerewolfBrain(new Learning()).think(p.build(), c).mode());
    }

    @Test
    void inReachLongEnoughIsAGrab() {
        WerewolfBrain brain = new WerewolfBrain(new Learning());
        P p = new P();
        p.sees = true;
        p.wolfX = 1;
        assertTrue(!brain.think(p.build(), c).caught());
        p.now = c.grabDelaySeconds + 0.01;
        assertTrue(brain.think(p.build(), c).caught());
    }

    @Test
    void losingSightItRunsToTheLastSeenSpotThenSearchesThere() {
        WerewolfBrain brain = new WerewolfBrain(new Learning());
        P p = new P();
        p.sees = true;
        p.wolfX = 5;
        brain.think(p.build(), c);
        p.sees = false;
        p.now = 1;
        WerewolfBrain.Thought t = brain.think(p.build(), c);
        assertEquals(Mode.Pursue, t.mode());
        assertEquals(0, t.target().x, 1e-9, "it goes where the player was, not where it is now");
        p.now = 1 + c.pursueSeconds;
        assertEquals(Mode.Search, brain.think(p.build(), c).mode());
    }

    @Test
    void aHiddenPlayerIsSmelledOnlyWhileTheirScentIsFresh() {
        P p = new P();
        p.hidden = true;
        p.hideSpot = wardrobe;
        p.wolfX = 1;
        p.hideScentAge = c.hideFreshScentSeconds + 5;
        assertEquals(Mode.Roam, new WerewolfBrain(new Learning()).think(p.build(), c).mode());
        p.hideScentAge = 2;
        assertEquals(Mode.Chase, new WerewolfBrain(new Learning()).think(p.build(), c).mode());
    }

    @Test
    void fireMakesItBackOffThenCircle() {
        WerewolfBrain brain = new WerewolfBrain(new Learning());
        P p = new P();
        p.wolfX = 3;
        p.braziers = List.of(new Vector3d(1, 0, 0));
        WerewolfBrain.Thought t = brain.think(p.build(), c);
        assertEquals(Mode.Fear, t.mode());
        assertTrue(t.target().x > 3, "backs away from the fire");
        p.braziers = List.of(new Vector3d(-20, 0, 0));
        p.now = c.fearSeconds + 0.1;
        assertEquals(Mode.Circle, brain.think(p.build(), c).mode());
    }

    @Test
    void aTorchCountsAsATacticButNotOnceItLearnedToFlank() {
        P p = new P();
        p.torch = true;
        p.wolfX = 3;
        assertEquals("torch", new WerewolfBrain(new Learning()).think(p.build(), c).tactic());

        Learning learned = new Learning();
        for (int i = 0; i < c.torchLearnCount; i++) learned.record("torch", c);
        p.behind = true;
        p.sees = true;
        assertEquals(Mode.Chase, new WerewolfBrain(learned).think(p.build(), c).mode(), "from behind the torch does not hold it back");
    }

    @Test
    void loudNoisesAreStalkedFaintOnesWalkedTo() {
        P p = new P();
        p.heardKind = "Walk";
        p.heardAt = new Vector3d(10, 0, 0);
        p.heardVolume = 0.2;
        assertEquals(Mode.Investigate, new WerewolfBrain(new Learning()).think(p.build(), c).mode());
        p.heardVolume = 0.9;
        assertEquals(Mode.Stalk, new WerewolfBrain(new Learning()).think(p.build(), c).mode());
    }

    @Test
    void afterSearchingItChecksHidingPlacesOfTheKindItLearned() {
        Learning learned = new Learning();
        for (int i = 0; i < c.hideLearnCount; i++) learned.record("hide:wardrobe", c);
        WerewolfBrain brain = new WerewolfBrain(learned);
        P p = new P();
        p.hides = List.of(new MapLayout.Spot("hide", "chest", 12, 0, 0, 0), new MapLayout.Spot("hide", "wardrobe", 14, 0, 0, 0));
        p.heardKind = "Walk";
        p.heardAt = new Vector3d(10, 0, 0);
        p.heardVolume = 0.2;
        p.wolfX = 10;
        assertEquals(Mode.Search, brain.think(p.build(), c).mode());
        p.heardAt = null;
        p.now = c.searchSeconds + 0.1;
        WerewolfBrain.Thought t = brain.think(p.build(), c);
        assertEquals(Mode.CheckHide, t.mode());
        assertEquals(14, t.target().x, 1e-9, "the wardrobe, not the chest");
    }

    @Test
    void withNothingSensedItFollowsTheDirectorsHint() {
        P p = new P();
        p.hint = new MapLayout.Spot("point", "", 7, 0, 7, 0);
        WerewolfBrain.Thought t = new WerewolfBrain(new Learning()).think(p.build(), c);
        assertEquals(Mode.Roam, t.mode());
        assertEquals(7, t.target().z, 1e-9);
    }

    @Test
    void darknessCrouchingAndTorchesChangeHowFarItSees() {
        MapLayout.Region dark = new MapLayout.Region("cellar", 0, 0, 0, 1, 1, 1);
        dark.darkness = 1;
        MapLayout.Region garden = new MapLayout.Region("garden", 0, 0, 0, 1, 1, 1);
        garden.outdoor = true;
        assertEquals(c.sightRange, WerewolfBrain.sightRange(c, null, null, false, false), 1e-9);
        assertEquals(c.sightRange * (1 - c.darkVisibilityCut), WerewolfBrain.sightRange(c, dark, null, false, false), 1e-9);
        assertEquals(c.sightRange * (1 - c.darkSightCut), WerewolfBrain.sightRange(c, null, dark, false, false), 1e-9);
        assertEquals(c.sightRange * c.crouchVisibility, WerewolfBrain.sightRange(c, null, null, true, false), 1e-9);
        assertTrue(WerewolfBrain.sightRange(c, dark, null, false, true) > WerewolfBrain.sightRange(c, dark, null, false, false));
        assertEquals(c.sightRange * c.outdoorSight, WerewolfBrain.sightRange(c, garden, null, false, false), 1e-9);
    }
}
