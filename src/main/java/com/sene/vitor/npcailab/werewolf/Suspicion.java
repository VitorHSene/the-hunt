package com.sene.vitor.npcailab.werewolf;

import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.List;

/**
 * The wolf's memory of suspicious places, as a heat level that halves over time.
 * Nearby clues add to the same place, and decay is worked out when read, so nothing ticks. lookBack
 * lets the wolf glance back at a hot place as it walks away.
 */
public final class Suspicion {

    public static final class Place {
        public final Vector3d at;
        double level, time;
        public String why;
        int looks;
        double lookedAt;
        boolean visited;

        Place(Vector3d at) {
            this.at = new Vector3d(at);
        }

        public double level(double now, double halfLife) {
            return level * Math.pow(0.5, (now - time) / halfLife);
        }

        public int looks() { return looks; }
    }

    public record Settings(double halfLife, double mergeRadius, double placeRadius, double lookBackMin,
            int maxLookBacks, double lookBackSpacing) {}

    private final List<Place> places = new ArrayList<>();

    public Place add(Vector3d at, double amount, String why, double now, Settings s) {
        Place best = null;
        double bestD = s.mergeRadius();
        for (Place p : places) {
            double d = p.at.distance(at);
            if (d <= bestD) {
                best = p;
                bestD = d;
            }
        }
        if (best == null) {
            best = new Place(at);
            places.add(best);
        }
        best.level = Math.min(1, best.level(now, s.halfLife()) + amount);
        best.time = now;
        best.why = why;
        return best;
    }

    public Place strongest(Vector3d from, double range, double min, double now, Settings s) {
        prune(now, s);
        Place best = null;
        double bestLevel = min;
        for (Place p : places) {
            double l = p.level(now, s.halfLife());
            if (l >= bestLevel && p.at.distance(from) <= range) {
                best = p;
                bestLevel = l;
            }
        }
        return best;
    }

    public void checked(Place p, double keep, double now, Settings s) {
        p.level = p.level(now, s.halfLife()) * keep;
        p.time = now;
    }

    public Place lookBack(Vector3d wolf, double now, Settings s) {
        visit(wolf, s);
        Place due = null;
        for (Place p : places) {
            double l = p.level(now, s.halfLife()), d = p.at.distance(wolf);
            if (d <= s.placeRadius()) continue;
            if (d > s.placeRadius() + (s.maxLookBacks() + 1) * s.lookBackSpacing()) p.visited = false;
            if (!p.visited || due != null) continue;
            int allowed = l < s.lookBackMin() ? 0 : (int) Math.ceil(l * s.maxLookBacks());
            if (p.looks >= allowed) {
                p.visited = false;
                continue;
            }
            if (d >= p.lookedAt + s.lookBackSpacing() * (1 - 0.5 * l)) {
                p.looks++;
                p.lookedAt = d;
                due = p;
            }
        }
        return due;
    }

    public void visit(Vector3d wolf, Settings s) {
        for (Place p : places) {
            if (p.at.distance(wolf) > s.placeRadius()) continue;
            p.visited = true;
            p.looks = 0;
            p.lookedAt = s.placeRadius();
        }
    }

    public int allowedLooks(Place p, double now, Settings s) {
        double l = p.level(now, s.halfLife());
        return l < s.lookBackMin() ? 0 : (int) Math.ceil(l * s.maxLookBacks());
    }

    public List<Place> places(double now, Settings s) {
        prune(now, s);
        return places;
    }

    private void prune(double now, Settings s) {
        places.removeIf(p -> p.level(now, s.halfLife()) < 0.02);
    }
}
