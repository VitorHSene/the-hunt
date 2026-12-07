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

final class WolfDread {

    record Input(double distance, String top, double seen, boolean hidden, int step) {}

    private final Werewolf w;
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
        Vector3d at = Werewolf.position(store, ref), wolfAt = wolf == null ? null : Werewolf.position(store, wolf);
        boolean hidden = Survival.isHidden(uuid);
        WolfMind mind = wolf == null ? null : WolfMind.of(wolf);
        double seen = mind == null ? 0 : Math.max(Math.max(mind.meter("Focused"), mind.meter("Main")), Math.max(mind.meter("Peripheral"), mind.meter("Close")));
        if (hidden && mind != null) seen = Math.max(seen, mind.hiddenMeter);
        String top = state == null ? "" : state.split("\\.")[0];
        match.apply(new Input(at == null || wolfAt == null ? Double.POSITIVE_INFINITY : at.distance(wolfAt), top, seen, hidden, step));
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

            int next = c.fxVignette ? level(dread, level) : 0;
            if (in.hidden() && c.fxHidden) next = Math.min(next, c.fxHiddenVignetteMax);
            if (next != level) log("vignette %d -> %d (dread %.2f, wolf %s, %s, seen %.2f)", level, next, dread, dist(in.distance()), in.top(), in.seen());
            level = next;
            if (uuid != null) Survival.dread(uuid, level, in.hidden() && c.fxHidden, test);

            boolean hit = listed(c.fxHitStates, in.top());
            if (c.fxHit && hit && !in.top().equals(lastTop) && !listed(c.fxHitStates, lastTop)) {
                if (uuid != null) Survival.flash(uuid, Survival.Flash.RED, c.fxHitFlashSeconds, test);
                String shake = shake(c.fxHitShake, c.fxHitShakeIntensity);
                heartDue = now;
                log("hit: wolf entered %s at %s: red flash %.2f s, shake %s", in.top(), dist(in.distance()), c.fxHitFlashSeconds, shake);
            }
            lastTop = in.top();

            boolean seenNow = in.seen() >= c.fxSpottedMeter;
            if (c.fxSpotted && seenNow && !wasSeen && !hit && now - spottedAt >= c.fxSpottedCooldown) {
                spottedAt = now;
                heartDue = now;
                if (uuid != null) Survival.flash(uuid, Survival.Flash.SPOTTED, c.fxSpottedSeconds, test);
                log("spotted: meter %.2f at %s (%s): edge pulse %.2f s, heart kick", in.seen(), dist(in.distance()), in.top(), c.fxSpottedSeconds);
            }
            wasSeen = seenNow;

            if (c.fxStepShake && in.step() > 0 && (!in.hidden() || c.fxHiddenStepShake)) {
                String effect = stepShake(c.fxStepShakes, in.distance(), in.step() == 2);
                if (effect != null) log("step shake %s at %s (%s)", shake(effect, c.fxStepShakeIntensity), dist(in.distance()), in.step() == 2 ? "run" : "walk");
            }

            if (c.fxHeartbeat && dread >= c.fxHeartMinDread) {
                if (now >= heartDue) {
                    double interval = heartInterval(c, dread);
                    heartDue = now + interval;
                    float volume = (float) ((c.fxHeartVolumeMin + (c.fxHeartVolumeMax - c.fxHeartVolumeMin) * dread) * (in.hidden() ? c.fxHiddenHeartScale : 1));
                    sound(c.fxHeartSound, volume);
                    if (++beats == 1 || (c.fxLogBeats > 0 && beats % c.fxLogBeats == 0))
                        log("heartbeat #%d, next in %.2f s, volume %.2f (dread %.2f, wolf %s, %s)", beats, interval, volume, dread, dist(in.distance()), in.top());
                }
            } else {
                heartDue = 0;
            }

            if (c.fxHidden && in.hidden() && !near) {
                if (breathDue == 0) breathDue = now + 0.8;
                if (now >= breathDue) {
                    breathDue = now + c.fxBreathSeconds;
                    sound(c.fxBreathSound, (float) c.fxBreathVolume);
                    log("breath (hidden, wolf %s)", dist(in.distance()));
                }
            } else if (!in.hidden()) {
                breathDue = 0;
            }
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
            if (pr != null) pr.getPacketHandler().writeNoCache(intensity > 0 ? effect.createCameraShakePacket((float) intensity) : effect.createCameraShakePacket());
            return intensity > 0 ? String.format("%s x%.2f", id, intensity) : id;
        }

        private void log(String format, Object... args) {
            if (w.config().fxLog) w.log("fx%s %s: %s", pr == null ? " dry" : test ? " test" : "", pr == null ? "console" : pr.getUsername(), String.format(format, args));
        }
    }


    static final String TESTS = "dread, spotted, hit, step, hidden, jumpscare, clear";

    String test(PlayerRef pr, World world, String effect) {
        if (pr == null && (effect.equalsIgnoreCase("jumpscare") || effect.equalsIgnoreCase("clear"))) return effect + " needs a player.";
        WerewolfConfig c = w.config();
        double far = c.fxDreadFar, near = c.fxDreadNear;
        return switch (effect.toLowerCase()) {
            case "dread" -> run(pr, world, 8, t -> new Input(t < 6 ? far - (far - near) * t / 6 : near, "Hunt", 0, false, 0),
                    "Dread ramp: the wolf hunting from " + (int) far + " b to " + (int) near + " b over 6 s, vignette and heartbeat grow.");
            case "spotted" -> run(pr, world, 2.5, t -> new Input(15, "Patrol", t < 0.3 ? 0 : 0.5, false, 0),
                    "Spotted: edge pulse and one heart kick at 0.3 s.");
            case "hit" -> {
                if (pr != null) HytaleServer.get().getTaskScheduler().schedule(() -> world.execute(() -> sound2d(pr, c.soundOnChase)), 300, TimeUnit.MILLISECONDS);
                yield run(pr, world, 2.5, t -> new Input(10, t < 0.3 ? "Patrol" : "Chase", 0, false, 0),
                        "Hit: red flash, shake and roar as the wolf enters Chase at 0.3 s.");
            }
            case "step" -> {
                double[] times = {0.2, 0.8, 1.4, 2.0}, dist = {3, 7, 12, 3};
                int[] next = {0};
                yield run(pr, world, 3, t -> {
                    if (next[0] >= times.length || t < times[next[0]]) return new Input(dist[Math.max(0, next[0] - 1)], "Patrol", 0, false, 0);
                    int i = next[0]++;
                    return new Input(dist[i], "Patrol", 0, false, i == 3 ? 2 : 1);
                }, "Steps: walk at 3, 7 and 12 b, then a run step at 3 b, 0.6 s apart.");
            }
            case "hidden" -> run(pr, world, 10, t -> new Input(t >= 4 && t < 7 ? 4 : 20, t >= 4 && t < 7 ? "Search" : "Patrol", 0, true, 0),
                    "Hidden: tight view and breathing; the wolf passes at 4 b from 4 s to 7 s (breath held, heart jumps).");
            case "jumpscare" -> {
                Ref<EntityStore> wolf = w.wolf(), ref = pr.getReference();
                if (wolf == null || ref == null || wolf.getStore() != ref.getStore()) yield "No wolf in your world: /sv wolf spawn first.";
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
            if (t >= seconds || (pr != null && (pr.getReference() == null || !pr.getReference().isValid()))) {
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

    String assets() {
        WerewolfConfig c = w.config();
        StringBuilder b = new StringBuilder();
        for (String id : new String[]{c.fxHeartSound, c.fxBreathSound})
            if (!id.isBlank()) b.append(' ').append(id).append(SoundEvent.getAssetMap().getIndex(id) >= 0 ? " ok" : " MISSING");
        for (String band : (c.fxHitShake + "," + c.jumpscareShake + "," + c.fxStepShakes).split(",")) {
            String id = band.split("@")[0].trim();
            if (!id.isEmpty()) b.append(' ').append(id).append(CameraEffect.getAssetMap().getAsset(id) != null ? " ok" : " MISSING");
        }
        return b.toString().trim();
    }


    static double dread(WerewolfConfig c, double distance, String top, double seen) {
        if (Double.isInfinite(distance)) return 0;
        double close = Math.max(0, Math.min(1, (c.fxDreadFar - distance) / Math.max(0.01, c.fxDreadFar - c.fxDreadNear)));
        return Math.max(0, Math.min(1, close * weight(c.fxDreadStates, top, c.fxDreadStateDefault) + seen * c.fxDreadSeenBoost * (close > 0 ? 1 : 0)));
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
        double scaled = dread * 4;
        int target = (int) Math.max(0, Math.min(4, Math.round(scaled)));
        return Math.abs(scaled - current) > 0.6 ? target : current;
    }

    static double heartInterval(WerewolfConfig c, double dread) {
        double t = Math.max(0, Math.min(1, (dread - c.fxHeartMinDread) / Math.max(0.01, 1 - c.fxHeartMinDread)));
        return c.fxHeartSlowSeconds + (c.fxHeartFastSeconds - c.fxHeartSlowSeconds) * t;
    }

    static String stepShake(String bands, double distance, boolean running) {
        String[] list = bands.split(",");
        for (int i = 0; i < list.length; i++) {
            String[] kv = list[i].split("@");
            if (kv.length != 2) continue;
            if (distance <= Double.parseDouble(kv[1].trim())) return list[running ? Math.max(0, i - 1) : i].split("@")[0].trim();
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
