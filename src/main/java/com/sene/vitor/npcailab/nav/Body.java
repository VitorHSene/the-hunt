package com.sene.vitor.npcailab.nav;

/**
 * The wolf's collision size and how far it can step, jump and drop, in grid cells.
 * Sizes round up to whole cells; the epsilon keeps an exact 2.0 at two cells, not three.
 */
public record Body(double width, double height, double crouchHeight, int maxStep, int maxJump, int maxDrop) {

    public int footprint() {
        return Math.max(1, (int) Math.ceil(width - 1e-6));
    }

    public int standCells() {
        return Math.max(1, (int) Math.ceil(height - 1e-6));
    }

    public int crouchCells() {
        return Math.max(1, (int) Math.ceil(crouchHeight - 1e-6));
    }

    @Override
    public String toString() {
        return String.format("width %.2f (footprint %d), height %.2f (%d cells), crouched %.2f (%d cells), step %d, jump %d, drop %d",
                width, footprint(), height, standCells(), crouchHeight, crouchCells(), maxStep, maxJump, maxDrop);
    }
}
