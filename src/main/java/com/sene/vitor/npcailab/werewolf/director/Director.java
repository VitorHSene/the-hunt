package com.sene.vitor.npcailab.werewolf.director;

import com.sene.vitor.npcailab.nav.WalkGrid;
import com.sene.vitor.npcailab.werewolf.WerewolfConfig;
import org.joml.Vector3d;

import java.util.Random;

public final class Director {

    public enum Stage { FRONT, BACK }

    public record Hint(int id, Vector3d at, double radius, String why) {}

    private final Random random = new Random();
    private final DirectorHooks hooks;
    private double menace;
    private Stage stage = Stage.FRONT;
    private static final double REFUSE_LOG_SECONDS = 5;
    private double backLeft, sinceHint, refuseLogLeft;
    private Hint hint;
    private int nextId = 1;

    public Director(DirectorHooks hooks) {
        this.hooks = hooks;
    }

    public double menace() { return menace; }
    public void setMenace(double value) { menace = Math.max(0, Math.min(100, value)); }
    public Stage stage() { return stage; }
    public Hint hint() { return hint; }

    public Hint order(Vector3d at) {
        hint = new Hint(nextId++, new Vector3d(at), 0, "admin order");
        return hint;
    }

    public String tick(double dt, WerewolfConfig c, Vector3d player, Vector3d wolf, boolean seen, WalkGrid grid) {
        return tick(dt, c, player, wolf, seen, grid, null, null);
    }

    public String tick(double dt, WerewolfConfig c, Vector3d player, Vector3d wolf, boolean seen, WalkGrid grid, String busy, String broke) {
        if (player != null && wolf != null && stage == Stage.FRONT) {
            double d = player.distance(wolf);
            if (d <= c.menaceNearDistance) menace += c.menacePerSecondNear * (1 - d / c.menaceNearDistance) * dt;
            if (seen) menace += c.menacePerSecondSeen * dt;
        }
        menace = Math.max(0, Math.min(100, menace - c.menaceDecayPerSecond * dt));
        hooks.onTick(this, player, wolf);
        if (stage == Stage.BACK && broke != null) {
            stage = Stage.FRONT;
            sinceHint = 0;
            return String.format("director: back stage cut short, the wolf's senses took over (%s), menace %.0f", broke, menace);
        }
        if (stage == Stage.BACK) {
            backLeft -= dt;
            if (backLeft > 0) return null;
            stage = Stage.FRONT;
            menace = c.menaceAfterBreak;
            sinceHint = c.hintEverySeconds;
            return String.format("director: front stage again, menace %.0f", menace);
        }
        refuseLogLeft -= dt;
        if (menace >= c.menaceBreak && busy != null) {
            if (refuseLogLeft <= 0) {
                refuseLogLeft = REFUSE_LOG_SECONDS;
                return String.format("director: back stage refused, %s (menace %.0f)", busy, menace);
            }
        } else if (menace >= c.menaceBreak) {
            refuseLogLeft = 0;
            stage = Stage.BACK;
            backLeft = c.backStageSeconds;
            hooks.onBackStage(this);
            return String.format("director: menace %.0f, the wolf goes back stage for %.0fs", menace, c.backStageSeconds);
        }
        sinceHint += dt;
        if (player == null || sinceHint < c.hintEverySeconds) return null;
        if (hint != null && hint.radius() > 0 && sinceHint < c.hintMaxSeconds) {
            boolean reached = wolf != null && wolf.distance(hint.at()) <= c.hintReachedDistance;
            boolean playerLeft = player.distance(hint.at()) > hint.radius() * 1.5;
            if (!reached && !playerLeft) return null;
        }
        sinceHint = 0;
        double t = menace / 100, radius = c.hintRadiusCalm + (c.hintRadiusTense - c.hintRadiusCalm) * t;
        Vector3d at = pointNear(player, radius, grid);
        if (at == null) return null;
        hint = new Hint(nextId++, at, radius, String.format("menace %.0f", menace));
        return String.format("director: hint %d, search near %.0f %.0f %.0f (within %.0f of the player, menace %.0f)", hint.id(), at.x, at.y, at.z, radius, menace);
    }

    private Vector3d pointNear(Vector3d player, double radius, WalkGrid grid) {
        for (int i = 0; i < 24; i++) {
            double a = random.nextDouble() * Math.PI * 2, r = radius * (0.5 + 0.5 * random.nextDouble());
            double x = player.x + Math.sin(a) * r, z = player.z + Math.cos(a) * r;
            if (grid == null) return new Vector3d(x, player.y, z);
            int c = grid.nearest(x, player.y, z, 3);
            if (c >= 0) {
                double[] p = grid.center(c);
                return new Vector3d(p[0], p[1], p[2]);
            }
        }
        return null;
    }
}
