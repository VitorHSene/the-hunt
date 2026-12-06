package com.sene.vitor.npcailab.survival;

import com.sene.vitor.npcailab.survival.Directive.Mode;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class WerewolfBrain {

    public record Perception(
            double now, Vector3d wolf, Vector3d player,
            boolean sees, boolean playerRunning,
            boolean hidden, MapLayout.Spot hideSpot, double hideScentAge,
            boolean torch, boolean behindPlayer, List<Vector3d> braziers,
            String heardKind, Vector3d heardAt, double heardVolume,
            Vector3d scent,
            MapLayout.Spot hint, MapLayout.Spot spotNearPlayer, List<MapLayout.Spot> hideSpots,
            boolean breather) {}

    public record Thought(Mode mode, Vector3d target, boolean caught, String tactic, List<String> log) {}

    private final Learning learning;
    private Mode mode = Mode.Roam;
    private Vector3d target;
    private double goalSince;

    private Vector3d lastSeen;
    private double lastSeenAt = -1, seenSince = -1, grabSince = -1;
    private boolean chasing;

    private Vector3d fireAt;
    private boolean fireIsTorch;
    private double fearUntil = -1, circleUntil = -1, orbitAngle;

    private Vector3d investigateAt;
    private boolean investigateStalk;

    private Vector3d searchAt;
    private double searchUntil = -1;
    private MapLayout.Spot checking;
    private boolean sniffingSpot;
    private final Map<MapLayout.Spot, Double> checkedAt = new HashMap<>();

    public WerewolfBrain(Learning learning) {
        this.learning = learning;
    }

    public Mode mode() { return mode; }
    public Vector3d target() { return target; }

    public Thought think(Perception p, SurvivalConfig c) {
        List<String> log = new ArrayList<>();
        String tactic = null;
        double now = p.now();

        Vector3d fire = nearestFire(p, c);
        if (fire != null && now >= fearUntil) {
            boolean newEpisode = now >= circleUntil;
            fireAt = fire;
            fireIsTorch = p.torch() && fire.distance(p.player()) < 0.5;
            fearUntil = now + c.fearSeconds;
            circleUntil = fearUntil + c.circleSeconds;
            orbitAngle = Math.atan2(p.wolf().z - fire.z, p.wolf().x - fire.x);
            log.add(String.format("fear: %s at %.1f blocks, backing off %.0fs then circling",
                    fireIsTorch ? "torch" : "brazier", fire.distance(p.wolf()), c.fearSeconds));
            if (newEpisode && fireIsTorch) tactic = "torch";
        }
        if (now < circleUntil && fireAt != null) {
            if (fireIsTorch) fireAt = p.torch() ? p.player() : null;
            if (fireAt != null && now < fearUntil) {
                double r = (fireIsTorch ? c.torchFearDistance : c.brazierFearDistance) + 2;
                double away = Math.atan2(p.wolf().z - fireAt.z, p.wolf().x - fireAt.x);
                return done(Mode.Fear, new Vector3d(fireAt.x + Math.cos(away) * r, p.wolf().y, fireAt.z + Math.sin(away) * r), log, tactic, now);
            }
            boolean flank = fireAt != null && fireIsTorch && learning.knows("flankTorch");
            if (fireAt != null && !(flank && p.behindPlayer())) {
                return done(Mode.Circle, flank ? behind(p, c.circleRadius) : orbit(fireAt, p.wolf(), c), log, tactic, now);
            }
            if (flank) log.add("flank: got behind the torch holder, the torch no longer holds it back");
            circleUntil = -1;
        }

        if (p.sees()) {
            lastSeen = new Vector3d(p.player());
            lastSeenAt = now;
            if (seenSince < 0) {
                seenSince = now;
                log.add(String.format("sight: sees the player at %.1f blocks", p.wolf().distance(p.player())));
            }
            double distance = p.wolf().distance(p.player());
            boolean commit = chasing || distance <= c.commitDistance || now - seenSince >= c.stalkSeconds || p.playerRunning();
            if (commit && !chasing) {
                chasing = true;
                log.add(String.format("commit: sprinting at %.1f blocks (%s)", distance,
                        distance <= c.commitDistance ? "close" : p.playerRunning() ? "player ran" : "stalked long enough"));
            }
            clearGoals();
            if (!chasing) return done(Mode.Stalk, new Vector3d(p.player()), log, tactic, now);
            return grab(p, c, log, tactic);
        }
        seenSince = -1;

        if (p.hidden() && p.hideSpot() != null && p.wolf().distance(spotPos(p.hideSpot())) <= c.sniffDistance) {
            boolean freshScent = p.hideScentAge() <= c.hideFreshScentSeconds;
            boolean checkingIt = sniffingSpot && checking == p.hideSpot();
            if (freshScent || checkingIt) {
                log.add(String.format("hiding: found the player in the %s (%s)", kindOf(p.hideSpot()),
                        checkingIt ? "checked it" : String.format("scent %.1fs old", p.hideScentAge())));
                chasing = true;
                clearGoals();
                return grab(p, c, log, tactic);
            }
        }
        grabSince = -1;

        if (p.heardAt() != null && !p.breather()) {
            if (p.heardKind().equals("Lure") && learning.knows("doubtLures") && p.spotNearPlayer() != null) {
                investigateAt = spotPos(p.spotNearPlayer());
                investigateStalk = true;
                log.add("lure: ignores the lure, comes looking for whoever rang it");
            } else {
                investigateAt = new Vector3d(p.heardAt());
                investigateStalk = p.heardVolume() >= c.stalkVolume;
                log.add(String.format("noise: heard %s at %.2f, %s to %.0f %.0f %.0f", p.heardKind(), p.heardVolume(),
                        investigateStalk ? "stalking" : "walking", investigateAt.x, investigateAt.y, investigateAt.z));
            }
            goalSince = now;
            searchUntil = -1;
            searchAt = null;
            checking = null;
            sniffingSpot = false;
        }

        if (lastSeenAt >= 0) {
            if (now - lastSeenAt < c.pursueSeconds) {
                if (mode == Mode.Chase || mode == Mode.Stalk) log.add("lost: lost sight, running to where it last saw the player");
                chasing = false;
                return done(Mode.Pursue, lastSeen, log, tactic, now);
            }
            lastSeenAt = -1;
            chasing = false;
            startSearch(lastSeen, now, c.searchSeconds, log, "where it lost the player");
        }
        chasing = false;

        if (now < searchUntil) {
            return done(Mode.Search, searchAt, log, tactic, now);
        }
        if (sniffingSpot) {
            log.add("hiding: checked the " + kindOf(checking) + ", empty");
            checkedAt.put(checking, now);
            checking = null;
            sniffingSpot = false;
        }
        if (searchAt != null) {
            MapLayout.Spot spot = nextHideToCheck(p, searchAt, c);
            searchAt = null;
            if (spot != null) {
                checking = spot;
                log.add("hiding: learned the player hides in " + kindOf(spot) + "s, going to check one at "
                        + String.format("%.0f %.0f %.0f", spot.x, spot.y, spot.z));
            }
        }
        if (checking != null) {
            Vector3d at = spotPos(checking);
            if (p.wolf().distance(at) <= c.arriveDistance) {
                sniffingSpot = true;
                startSearch(at, now, c.checkHideSeconds, log, "sniffing the " + kindOf(checking));
                return done(Mode.Search, searchAt, log, tactic, now);
            }
            if (!stuck(now, c, Mode.CheckHide, log)) return done(Mode.CheckHide, at, log, tactic, now);
            checking = null;
        }

        if (investigateAt != null) {
            if (p.wolf().distance(investigateAt) <= c.arriveDistance) {
                startSearch(investigateAt, now, c.searchSeconds, log, "where the noise was");
                investigateAt = null;
                return done(Mode.Search, searchAt, log, tactic, now);
            }
            Mode m = investigateStalk ? Mode.Stalk : Mode.Investigate;
            if (!stuck(now, c, m, log)) return done(m, investigateAt, log, tactic, now);
            investigateAt = null;
        }

        if (p.scent() != null && !p.breather()) {
            if (mode != Mode.Track) log.add(String.format("scent: picked up a trail at %.0f %.0f %.0f", p.scent().x, p.scent().y, p.scent().z));
            return done(Mode.Track, p.scent(), log, tactic, now);
        }

        if (p.hint() != null) return done(Mode.Roam, spotPos(p.hint()), log, tactic, now);
        return done(Mode.Roam, new Vector3d(p.wolf()), log, tactic, now);
    }

    private Thought grab(Perception p, SurvivalConfig c, List<String> log, String tactic) {
        boolean caught = false;
        if (p.wolf().distance(p.player()) <= c.grabDistance) {
            if (grabSince < 0) grabSince = p.now();
            caught = p.now() - grabSince >= c.grabDelaySeconds;
        } else {
            grabSince = -1;
        }
        if (mode != Mode.Chase) goalSince = p.now();
        mode = Mode.Chase;
        target = new Vector3d(p.player());
        return new Thought(mode, target, caught, tactic, log);
    }

    private Thought done(Mode next, Vector3d at, List<String> log, String tactic, double now) {
        if (next != mode) goalSince = now;
        mode = next;
        target = at;
        return new Thought(mode, target, false, tactic, log);
    }

    private boolean stuck(double now, SurvivalConfig c, Mode m, List<String> log) {
        if (mode != m || now - goalSince < c.giveUpSeconds) return false;
        log.add(String.format("stuck: could not reach its %s target in %.0fs, dropping it", m, c.giveUpSeconds));
        goalSince = now;
        return true;
    }

    private void startSearch(Vector3d at, double now, double seconds, List<String> log, String why) {
        searchAt = new Vector3d(at);
        searchUntil = now + seconds;
        log.add(String.format("search: searching %s for %.0fs", why, seconds));
    }

    private void clearGoals() {
        investigateAt = null;
        searchUntil = -1;
        searchAt = null;
        checking = null;
        sniffingSpot = false;
    }

    private MapLayout.Spot nextHideToCheck(Perception p, Vector3d around, SurvivalConfig c) {
        List<String> kinds = learning.checkedKinds();
        if (kinds.isEmpty()) return null;
        MapLayout.Spot best = null;
        double bestDistance = c.checkHideRadius;
        for (MapLayout.Spot s : p.hideSpots()) {
            if (!kinds.contains(kindOf(s))) continue;
            Double checked = checkedAt.get(s);
            if (checked != null && p.now() - checked < c.searchSeconds * 4) continue;
            double d = s.distanceTo(around.x, around.y, around.z);
            if (d <= bestDistance) {
                bestDistance = d;
                best = s;
            }
        }
        return best;
    }

    private Vector3d nearestFire(Perception p, SurvivalConfig c) {
        Vector3d best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Vector3d b : p.braziers()) {
            double d = b.distance(p.wolf());
            if (d <= c.brazierFearDistance && d < bestDistance) {
                bestDistance = d;
                best = b;
            }
        }
        boolean torchScares = p.torch() && !(learning.knows("flankTorch") && p.behindPlayer());
        if (torchScares) {
            double d = p.player().distance(p.wolf());
            if (d <= c.torchFearDistance && d < bestDistance) best = p.player();
        }
        return best;
    }

    private Vector3d orbit(Vector3d center, Vector3d wolf, SurvivalConfig c) {
        orbitAngle += Math.toRadians(30);
        return new Vector3d(center.x + Math.cos(orbitAngle) * c.circleRadius, wolf.y, center.z + Math.sin(orbitAngle) * c.circleRadius);
    }

    private static Vector3d behind(Perception p, double radius) {
        double side = Math.atan2(p.wolf().z - p.player().z, p.wolf().x - p.player().x) + Math.PI / 2;
        return new Vector3d(p.player().x + Math.cos(side) * radius, p.player().y, p.player().z + Math.sin(side) * radius);
    }

    public static double sightRange(SurvivalConfig c, MapLayout.Region playerRegion, MapLayout.Region wolfRegion,
                                    boolean crouching, boolean torch) {
        double playerDark = playerRegion == null ? 0 : playerRegion.darkness;
        double wolfDark = wolfRegion == null ? 0 : wolfRegion.darkness;
        double range = c.sightRange * (1 - c.darkVisibilityCut * playerDark) * (1 - c.darkSightCut * wolfDark);
        if (crouching) range *= c.crouchVisibility;
        if (torch) range *= c.torchVisibility;
        if (playerRegion != null && playerRegion.outdoor) range *= c.outdoorSight;
        return Math.max(0, range);
    }

    static Vector3d spotPos(MapLayout.Spot s) {
        return new Vector3d(s.x, s.y, s.z);
    }

    static String kindOf(MapLayout.Spot s) {
        return s.kind == null || s.kind.isEmpty() ? "spot" : s.kind;
    }
}
