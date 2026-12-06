package com.sene.vitor.npcailab.survival;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public final class Director {

    public enum Phase { NORMAL, BREATHER, PRESSURE }

    private double tension, highFor, calmFor, phaseLeft;
    private double sinceHint = Double.MAX_VALUE;
    private Phase phase = Phase.NORMAL;

    public double tension() { return tension; }
    public Phase phase() { return phase; }

    public List<String> update(double dt, double distance, boolean seen, SurvivalConfig c) {
        List<String> events = new ArrayList<>();
        double gain = 0;
        if (distance < c.proximityRange) gain += c.proximityGain * (1 - distance / c.proximityRange);
        if (seen) gain += c.sightGain;
        tension = clamp(gain > 0 ? tension + gain * dt : tension - c.calmDecay * dt);
        sinceHint += dt;

        switch (phase) {
            case NORMAL -> {
                highFor = tension >= c.highTension ? highFor + dt : 0;
                calmFor = tension <= c.lowTension ? calmFor + dt : 0;
                if (highFor >= c.highSeconds) {
                    enter(Phase.BREATHER, c.breatherSeconds);
                    events.add(String.format("breather: tension %.2f for %.0fs, sending the werewolf away for %.0fs",
                            tension, c.highSeconds, c.breatherSeconds));
                } else if (calmFor >= c.calmSeconds) {
                    enter(Phase.PRESSURE, c.pressureSeconds);
                    events.add(String.format("pressure: calm %.2f for %.0fs, bringing the werewolf close for %.0fs",
                            tension, c.calmSeconds, c.pressureSeconds));
                }
            }
            case BREATHER, PRESSURE -> {
                phaseLeft -= dt;
                boolean foundYou = phase == Phase.PRESSURE && tension >= c.highTension;
                if (phaseLeft <= 0 || foundYou) {
                    events.add(String.format("%s over (%s), back to normal at tension %.2f",
                            phase.name().toLowerCase(), foundYou ? "tension high" : "time", tension));
                    enter(Phase.NORMAL, 0);
                }
            }
        }
        return events;
    }

    private void enter(Phase next, double seconds) {
        phase = next;
        phaseLeft = seconds;
        highFor = 0;
        calmFor = 0;
        sinceHint = Double.MAX_VALUE;
    }

    public boolean hintDue(SurvivalConfig c) {
        return sinceHint >= c.hintEverySeconds;
    }

    public void hinted() {
        sinceHint = 0;
    }

    public static MapLayout.Spot pickHint(Phase phase, double px, double py, double pz, List<MapLayout.Spot> spots,
                                          MapLayout.Spot den, double fuzz, Random random) {
        if (phase == Phase.BREATHER && den != null) return den;
        MapLayout.Spot nearest = null, farthest = null;
        List<MapLayout.Spot> near = new ArrayList<>();
        for (MapLayout.Spot s : spots) {
            double d = s.distanceTo(px, py, pz);
            if (nearest == null || d < nearest.distanceTo(px, py, pz)) nearest = s;
            if (farthest == null || d > farthest.distanceTo(px, py, pz)) farthest = s;
            if (d <= fuzz) near.add(s);
        }
        return switch (phase) {
            case BREATHER -> farthest;
            case PRESSURE -> nearest;
            case NORMAL -> near.isEmpty() ? nearest : near.get(random.nextInt(near.size()));
        };
    }

    private static double clamp(double v) {
        return Math.max(0, Math.min(1, v));
    }
}
