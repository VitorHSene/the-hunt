package com.sene.vitor.npcailab.corecomponents.hunt;

public record HuntScore(double facingAway, double hurt, double packSupport, double alone, double fleeing,
        double standsGround) {

    public record Weights(double facingAway, double hurt, double packSupport, double alone, double fleeing,
            double standsGround) {}

    public double score(Weights w) {
        double positive = w.facingAway() + w.hurt() + w.packSupport() + w.alone() + w.fleeing();
        if (positive <= 0) return 0;
        double sum = w.facingAway() * facingAway + w.hurt() * hurt + w.packSupport() * packSupport
                + w.alone() * alone + w.fleeing() * fleeing - w.standsGround() * standsGround;
        return Math.max(0, Math.min(1, sum / positive));
    }

    public String describe() {
        return String.format("back %.0f hurt %.2f pack %.2f alone %.0f fleeing %.0f stands %.0f",
                facingAway, hurt, packSupport, alone, fleeing, standsGround);
    }
}
