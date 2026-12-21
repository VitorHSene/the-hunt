package com.sene.vitor.npcailab.werewolf;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.SoundCategory;
import com.hypixel.hytale.server.core.HytaleServer;
import com.hypixel.hytale.server.core.asset.type.camera.CameraEffect;
import com.hypixel.hytale.server.core.asset.type.soundevent.config.SoundEvent;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.SoundUtil;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.sene.vitor.npcailab.survival.Match;
import com.sene.vitor.npcailab.survival.Survival;
import org.joml.Vector3d;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.DoubleFunction;

/**
 * The fear effects on the match player: vignette, heartbeat, hit flash, spotted pulse, step shakes
 * and held breath while hidden.
 * Everything follows the wolf's distance, state and how much it has seen the player. The vignette has
 * hysteresis so it does not flicker. Effects live in a Session, so the fx test commands replay the
 * same code with scripted input.
 */
public final class WolfDread {

    record Input(double distance, String top, double seen, boolean hidden, int step) {}

    private final Werewolf w;
    private static final int RUN_STEP = 2;
    private static final double FIRST_BREATH_DELAY = 0.8;
    private static final double MIN_SPAN = 0.01;
    private static final int VIGNETTE_LAYERS = 4;
    private static final double VIGNETTE_HYSTERESIS = 0.6;

    private Session match;
    private final Set<String> warned = new HashSet<>();

    WolfDread(Werewolf w) {
        this.w = w;
    }

    void tick(Store<EntityStore> store, Ref<EntityStore> wolf, String state, int step) {
        UUID uuid = Survival.state() == Match.State.RUNNING ? Survival.matchPlayer() : null;
        PlayerRef pr = uuid == null ? null : Universe.get().getPlayer(uuid);
        Ref<EntityStore> ref = pr == null ? null : pr.getReference();
        boolean live = ref != null && ref.isValid() && ref.getStore() == store && !WolfJumpscare.active(uuid);
        if (match != null && (!live || !match.uuid.equals(uuid))) {
            match.clear(uuid == null ? "match over" : "jumpscare or player gone");
            match = null;
        }
        if (!live) return;
        if (match == null) match = new Session(pr, false);
        Vector3d at = Werewolf.position(store, ref);
        Vector3d wolfAt = wolf == null ? null : Werewolf.position(store, wolf);
        boolean hidden = Survival.isHidden(uuid);
        WolfMind mind = wolf == null ? null : WolfMind.of(wolf);
        double seen = mind == null ? 0 : mind.seenMeter();
        if (hidden && mind != null) seen = Math.max(seen, mind.hiddenMeter);
        String top = state == null ? "" : state.split("\\.")[0];
        double distance = at == null || wolfAt == null ? Double.POSITIVE_INFINITY : at.distance(wolfAt);
        match.apply(new Input(distance, top, seen, hidden, step));
    }

    void stop(UUID uuid, String why) {
        if (match != null && match.uuid.equals(uuid)) {
            match.clear(why);
            match = null;
        }
    }


    final class Session {
        final PlayerRef pr;
        final UUID uuid;
        final boolean test;
        int level, beats;
        double heartDue, breathDue, spottedAt = -1e9;
        boolean wasSeen, wasNear;
        String lastTop = "";

        Session(PlayerRef pr, boolean test) {
            this.pr = pr;
            this.uuid = pr == null ? null : pr.getUuid();
            this.test = test;
        }

        void apply(Input in) {
            WerewolfConfig c = w.config();
            double now = Werewolf.seconds();
            boolean near = in.hidden() && in.distance() <= c.fxHiddenNearDistance;
            double dread = dread(c, in.distance(), in.top(), in.seen());
            if (near) dread = Math.max(dread, c.fxHiddenNearDread);
            if (near && !wasNear) {
                heartDue = now;
                log("hidden, wolf passing %.1f b: breath held, heart jumps to %.2f", in.distance(), dread);
            }
            wasNear = near;

            applyVignette(c, in, dread);
            boolean hit = applyHit(c, in, now);
            applySpotted(c, in, now, hit);
            applyStepShake(c, in);
            applyHeartbeat(c, in, now, dread);
            applyBreath(c, in, now, near);
        }

        private void applyVignette(WerewolfConfig c, Input in, double dread) {
            int next = c.fxVignette ? level(dread, level) : 0;
            boolean hiddenView = in.hidden() && c.fxHidden;
            if (hiddenView) next = Math.min(next, c.fxHiddenVignetteMax);
            if (next != level) {
                log("vignette %d -> %d (dread %.2f, wolf %s, %s, seen %.2f)", level, next, dread, dist(in.distance()),
                        in.top(), in.seen());
            }
            level = next;
            if (uuid != null) Survival.dread(uuid, level, hiddenView, test);
        }

        private boolean applyHit(WerewolfConfig c, Input in, double now) {
            boolean hit = listed(c.fxHitStates, in.top());
            boolean entered = hit && !in.top().equals(lastTop) && !listed(c.fxHitStates, lastTop);
            lastTop = in.top();
            if (!c.fxHit || !entered) return hit;
            if (uuid != null) Survival.flash(uuid, Survival.Flash.RED, c.fxHitFlashSeconds, test);
            String shake = shake(c.fxHitShake, c.fxHitShakeIntensity);
            heartDue = now;
            log("hit: wolf entered %s at %s: red flash %.2f s, shake %s", in.top(), dist(in.distance()),
                    c.fxHitFlashSeconds, shake);
            return hit;
        }

        private void applySpotted(WerewolfConfig c, Input in, double now, boolean hit) {
            boolean seenNow = in.seen() >= c.fxSpottedMeter;
            boolean fresh = seenNow && !wasSeen && !hit && now - spottedAt >= c.fxSpottedCooldown;
            wasSeen = seenNow;
            if (!c.fxSpotted || !fresh) return;
            spottedAt = now;
            heartDue = now;
            if (uuid != null) Survival.flash(uuid, Survival.Flash.SPOTTED, c.fxSpottedSeconds, test);
            log("spotted: meter %.2f at %s (%s): edge pulse %.2f s, heart kick", in.seen(), dist(in.distance()),
                    in.top(), c.fxSpottedSeconds);
        }

        private void applyStepShake(WerewolfConfig c, Input in) {
            if (!c.fxStepShake || in.step() <= 0 || (in.hidden() && !c.fxHiddenStepShake)) return;
            boolean running = in.step() == RUN_STEP;
            String effect = stepShake(c.fxStepShakes, in.distance(), running);
            if (effect == null) return;
            String shake = shake(effect, c.fxStepShakeIntensity);
            log("step shake %s at %s (%s)", shake, dist(in.distance()), running ? "run" : "walk");
        }

        private void applyHeartbeat(WerewolfConfig c, Input in, double now, double dread) {
            if (!c.fxHeartbeat || dread < c.fxHeartMinDread) {
                heartDue = 0;
                return;
            }
            if (now < heartDue) return;
            double interval = heartInterval(c, dread);
            heartDue = now + interval;
            double loudness = c.fxHeartVolumeMin + (c.fxHeartVolumeMax - c.fxHeartVolumeMin) * dread;
            float volume = (float) (loudness * (in.hidden() ? c.fxHiddenHeartScale : 1));
            sound(c.fxHeartSound, volume);
            beats++;
            if (beats == 1 || (c.fxLogBeats > 0 && beats % c.fxLogBeats == 0)) {
                log("heartbeat #%d, next in %.2f s, volume %.2f (dread %.2f, wolf %s, %s)", beats, interval, volume,
                        dread, dist(in.distance()), in.top());
            }
        }

        private void applyBreath(WerewolfConfig c, Input in, double now, boolean near) {
            if (!in.hidden()) {
                breathDue = 0;
                return;
            }
            if (!c.fxHidden || near) return;
            if (breathDue == 0) breathDue = now + FIRST_BREATH_DELAY;
            if (now < breathDue) return;
            breathDue = now + c.fxBreathSeconds;
            sound(c.fxBreathSound, (float) c.fxBreathVolume);
            log("breath (hidden, wolf %s)", dist(in.distance()));
        }

        void clear(String why) {
            if (uuid != null && test) Survival.clearScreen(uuid);
            else if (uuid != null) Survival.dread(uuid, 0, false, false);
            log("cleared (%s)", why);
            level = 0;
        }

        private void sound(String id, float volume) {
            int index = id == null || id.isBlank() ? -1 : SoundEvent.getAssetMap().getIndex(id);
            if (index >= 0 && pr != null) SoundUtil.playSoundEvent2dToPlayer(pr, index, SoundCategory.SFX, volume, 1f);
            else if (index < 0 && id != null && !id.isBlank() && warned.add(id)) w.warn("fx: no sound event %s", id);
        }

        private String shake(String id, double intensity) {
            CameraEffect effect = id == null || id.isBlank() ? null : CameraEffect.getAssetMap().getAsset(id);
            if (effect == null) {
                if (id != null && !id.isBlank() && warned.add(id)) w.warn("fx: no camera effect %s", id);
                return "none";
            }
            if (pr != null) {
                var packet = intensity > 0 ? effect.createCameraShakePacket((float) intensity)
                        : effect.createCameraShakePacket();
                pr.getPacketHandler().writeNoCache(packet);
            }
            return intensity > 0 ? String.format("%s x%.2f", id, intensity) : id;
        }

        private void log(String format, Object... args) {
            if (!w.config().fxLog) return;
            String mode = pr == null ? " dry" : test ? " test" : "";
            String who = pr == null ? "console" : pr.getUsername();
            w.log("fx%s %s: %s", mode, who, String.format(format, args));
        }
    }


    public static final String TESTS = "dread, spotted, hit, step, hidden, jumpscare, clear";

    public String test(PlayerRef pr, World world, String effect) {
        boolean needsPlayer = effect.equalsIgnoreCase("jumpscare") || effect.equalsIgnoreCase("clear");
        if (pr == null && needsPlayer) return effect + " needs a player.";
        WerewolfConfig c = w.config();
        double far = c.fxDreadFar;
        double near = c.fxDreadNear;
        return switch (effect.toLowerCase()) {
            case "dread" -> run(pr, world, 8,
                    t -> new Input(t < 6 ? far - (far - near) * t / 6 : near, "Hunt", 0, false, 0),
                    "Dread ramp: the wolf hunting from " + (int) far + " b to " + (int) near
                            + " b over 6 s, vignette and heartbeat grow.");
            case "spotted" -> run(pr, world, 2.5, t -> new Input(15, "Patrol", t < 0.3 ? 0 : 0.5, false, 0),
                    "Spotted: edge pulse and one heart kick at 0.3 s.");
            case "hit" -> {
                if (pr != null) {
                    Runnable roar = () -> world.execute(() -> sound2d(pr, c.soundOnChase));
                    HytaleServer.get().getTaskScheduler().schedule(roar, 300, TimeUnit.MILLISECONDS);
                }
                yield run(pr, world, 2.5, t -> new Input(10, t < 0.3 ? "Patrol" : "Chase", 0, false, 0),
                        "Hit: red flash, shake and roar as the wolf enters Chase at 0.3 s.");
            }
            case "step" -> {
                double[] times = {0.2, 0.8, 1.4, 2.0};
                double[] dist = {3, 7, 12, 3};
                int[] next = {0};
                yield run(pr, world, 3, t -> {
                    if (next[0] >= times.length || t < times[next[0]]) {
                        return new Input(dist[Math.max(0, next[0] - 1)], "Patrol", 0, false, 0);
                    }
                    int i = next[0]++;
                    return new Input(dist[i], "Patrol", 0, false, i == 3 ? 2 : 1);
                }, "Steps: walk at 3, 7 and 12 b, then a run step at 3 b, 0.6 s apart.");
            }
            case "hidden" -> run(pr, world, 10, t -> {
                boolean passing = t >= 4 && t < 7;
                return new Input(passing ? 4 : 20, passing ? "Search" : "Patrol", 0, true, 0);
            }, "Hidden: tight view and breathing; the wolf passes at 4 b from 4 s to 7 s (breath held, heart jumps).");
            case "jumpscare" -> {
                Ref<EntityStore> wolf = w.wolf();
                Ref<EntityStore> ref = pr.getReference();
                if (wolf == null || ref == null || wolf.getStore() != ref.getStore()) {
                    yield "No wolf in your world: /sv wolf spawn first.";
                }
                Survival.dread(pr.getUuid(), 0, false, true);
                WolfJumpscare.play(w, ref.getStore(), wolf, ref, () -> Survival.clearScreen(pr.getUuid()));
                yield "Jumpscare with the current wolf, no catch.";
            }
            case "clear" -> {
                Survival.clearScreen(pr.getUuid());
                yield "Cleared.";
            }
            default -> "Effects: " + TESTS;
        };
    }

    private String run(PlayerRef pr, World world, double seconds, DoubleFunction<Input> input, String what) {
        Session s = new Session(pr, true);
        double start = Werewolf.seconds();
        s.log("start %s", what);
        ScheduledFuture<?>[] task = new ScheduledFuture<?>[1];
        task[0] = HytaleServer.get().getTaskScheduler().scheduleAtFixedRate(() -> world.execute(() -> {
            double t = Werewolf.seconds() - start;
            boolean playerGone = pr != null && (pr.getReference() == null || !pr.getReference().isValid());
            if (t >= seconds || playerGone) {
                task[0].cancel(false);
                s.clear("test over");
                return;
            }
            s.apply(input.apply(t));
        }), 0, 100, TimeUnit.MILLISECONDS);
        return what;
    }

    private void sound2d(PlayerRef pr, String id) {
        int index = id == null || id.isBlank() ? -1 : SoundEvent.getAssetMap().getIndex(id);
        if (index >= 0) SoundUtil.playSoundEvent2dToPlayer(pr, index, SoundCategory.SFX, 1f, 1f);
    }

    public String assets() {
        WerewolfConfig c = w.config();
        StringBuilder b = new StringBuilder();
        for (String id : new String[]{c.fxHeartSound, c.fxBreathSound, c.breathSound, c.sniffSound, c.creakSound,
                "SFX_Lab_Wolf_Growl_Far", "SFX_Lab_Wolf_Growl_Low", "SFX_Lab_Wolf_Call", c.soundOnInvestigate, c.soundOnChase, c.soundOnRush, c.soundOnKill, c.jumpscareSound}) {
            if (id.isBlank()) continue;
            boolean found = SoundEvent.getAssetMap().getIndex(id) >= 0;
            b.append(' ').append(id).append(found ? " ok" : " MISSING");
        }
        for (String band : (c.fxHitShake + "," + c.jumpscareShake + "," + c.fxStepShakes).split(",")) {
            String id = band.split("@")[0].trim();
            if (id.isEmpty()) continue;
            boolean found = CameraEffect.getAssetMap().getAsset(id) != null;
            b.append(' ').append(id).append(found ? " ok" : " MISSING");
        }
        return b.toString().trim();
    }


    static double dread(WerewolfConfig c, double distance, String top, double seen) {
        if (Double.isInfinite(distance)) return 0;
        double span = Math.max(MIN_SPAN, c.fxDreadFar - c.fxDreadNear);
        double close = clamp01((c.fxDreadFar - distance) / span);
        double stateWeight = weight(c.fxDreadStates, top, c.fxDreadStateDefault);
        double seenBoost = close > 0 ? seen * c.fxDreadSeenBoost : 0;
        return clamp01(close * stateWeight + seenBoost);
    }

    private static double clamp01(double v) {
        return Math.max(0, Math.min(1, v));
    }

    static double weight(String csv, String top, double fallback) {
        for (String pair : csv.split(",")) {
            String[] kv = pair.split("=");
            if (kv.length == 2 && kv[0].trim().equalsIgnoreCase(top)) {
                try {
                    return Double.parseDouble(kv[1].trim());
                } catch (NumberFormatException e) {
                    return fallback;
                }
            }
        }
        return fallback;
    }

    static int level(double dread, int current) {
        double scaled = dread * VIGNETTE_LAYERS;
        int target = (int) Math.max(0, Math.min(VIGNETTE_LAYERS, Math.round(scaled)));
        return Math.abs(scaled - current) > VIGNETTE_HYSTERESIS ? target : current;
    }

    static double heartInterval(WerewolfConfig c, double dread) {
        double t = clamp01((dread - c.fxHeartMinDread) / Math.max(MIN_SPAN, 1 - c.fxHeartMinDread));
        return c.fxHeartSlowSeconds + (c.fxHeartFastSeconds - c.fxHeartSlowSeconds) * t;
    }

    static String stepShake(String bands, double distance, boolean running) {
        String[] list = bands.split(",");
        for (int i = 0; i < list.length; i++) {
            String[] kv = list[i].split("@");
            if (kv.length != 2) continue;
            if (distance > Double.parseDouble(kv[1].trim())) continue;
            int band = running ? Math.max(0, i - 1) : i;
            return list[band].split("@")[0].trim();
        }
        return null;
    }

    private static boolean listed(String csv, String name) {
        for (String s : csv.split(",")) if (s.trim().equalsIgnoreCase(name)) return true;
        return false;
    }

    private static String dist(double d) {
        return Double.isInfinite(d) ? "none" : String.format("%.1f b", d);
    }
}
