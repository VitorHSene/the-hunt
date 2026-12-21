package com.sene.vitor.npcailab.werewolf.components;

import com.sene.vitor.npcailab.Perf;
import com.sene.vitor.npcailab.werewolf.Werewolf;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.npc.asset.builder.BuilderSupport;
import com.hypixel.hytale.server.npc.corecomponents.SensorBase;
import com.hypixel.hytale.server.npc.instructions.ExecutionSupport;
import com.hypixel.hytale.server.npc.sensorinfo.InfoProvider;
import com.hypixel.hytale.server.npc.sensorinfo.PositionProvider;
import com.sene.vitor.npcailab.survival.Survival;
import com.sene.vitor.npcailab.werewolf.WolfMind;
import com.sene.vitor.npcailab.werewolf.components.builders.BuilderSensorWolfSight;
import org.joml.Vector3d;

import javax.annotation.Nonnull;
import java.util.UUID;

/**
 * The wolf's sight: fills the Focused, Main and Peripheral meters while the player is in a cone and
 * in line of sight.
 * Line of sight runs against the block snapshot, aimed at the chest and the head. Light, a torch and
 * crouching change the fill rate, and a hidden player cannot be seen. Meters update at most every 20
 * ms per wolf, so several sight sensors in one role never fill them twice.
 */
public class SensorWolfSight extends SensorBase {

    private final BuilderSensorWolfSight.Cones cones;
    private final String cone;
    private final double minMeter;
    private final boolean updates;
    private final PositionProvider target = new PositionProvider();

    public SensorWolfSight(@Nonnull BuilderSensorWolfSight builder, @Nonnull BuilderSupport support) {
        super(builder);
        this.cones = builder.cones(support);
        this.cone = builder.getCone(support);
        this.minMeter = builder.getMinMeter(support);
        this.updates = builder.isUpdatesMeters(support);
        if (updates) meterCones = cones;
        Werewolf w = Werewolf.get();
        if (w != null && w.config().debug) w.log("sight sensor built: cone %s, updates meters %s", cone, updates);
    }

    @Override
    public boolean matches(@Nonnull Ref<EntityStore> ref, @Nonnull ExecutionSupport support, double dt,
            @Nonnull Store<EntityStore> store) {
        long started = Perf.start();
        boolean result = evaluate(ref, support, dt, store);
        Perf.stop("WolfSight", started);
        return result;
    }

    private boolean evaluate(@Nonnull Ref<EntityStore> ref, @Nonnull ExecutionSupport support, double dt,
            @Nonnull Store<EntityStore> store) {
        if (!super.matches(ref, support, dt, store)) {
            target.clear();
            return false;
        }
        WolfMind mind = WolfMind.of(ref);
        BuilderSensorWolfSight.Cones useCones = meterCones != null ? meterCones : cones;
        if (!mind.sightEvaluated) {
            mind.sightEvaluated = true;
            Werewolf w = Werewolf.get();
            if (w != null) w.log("sight: the meter sensor runs for this wolf");
        }
        Ref<EntityStore> player = WolfSenses.target(ref, store, useCones.mainRange());
        update(mind, ref, player, support, store, useCones);
        double meter = switch (cone) {
            case "Focused" -> mind.focused;
            case "Main" -> mind.main;
            case "Peripheral" -> mind.peripheral;
            default -> mind.strongest();
        };
        if (player == null || meter < minMeter) {
            target.clear();
            return false;
        }
        target.setTarget(player, store);
        return true;
    }

    private boolean lineOfSight(Ref<EntityStore> wolf, Ref<EntityStore> player, Vector3d eye, Vector3d feet,
            ExecutionSupport support, Store<EntityStore> store,
                                BuilderSensorWolfSight.Cones cones) {
        Werewolf w = Werewolf.get();
        var grid = w == null ? null : w.nav().grid();
        if (cones.engineLineOfSight() || grid == null) return support.getPositionCache().hasLineOfSight(wolf, player,
                store);
        var blocks = grid.blocks();
        return blocks.clearLine(eye.x, eye.y, eye.z, feet.x, feet.y + 1.0, feet.z, cones.doorsBlockSight())
                || blocks.clearLine(eye.x, eye.y, eye.z, feet.x, feet.y + 1.6, feet.z, cones.doorsBlockSight());
    }

    private static boolean warnedNoPlayerRef;
    private static volatile BuilderSensorWolfSight.Cones meterCones;

    private void update(WolfMind mind, Ref<EntityStore> wolf, Ref<EntityStore> player, ExecutionSupport support,
            Store<EntityStore> store,
                        BuilderSensorWolfSight.Cones cones) {
        long now = System.nanoTime();
        double dt = Math.min(0.5, (now - mind.sightUpdatedNanos) / 1e9);
        if (dt < 0.02) return;
        mind.sightUpdatedNanos = now;
        mind.cones = cones;
        mind.rayFrom = null;
        String in = "";
        double distance = 0, gain = 0;
        UUID uuid = WolfSenses.uuid(store, player);
        if (!warnedNoPlayerRef && WolfSenses.noPlayerRefComponent(store, player)) {
            warnedNoPlayerRef = true;
            Werewolf w = Werewolf.get();
            if (w != null) w.log("sight: the player entity has no PlayerRef component; uuid from the player list: %s",
                    uuid);
        }
        if (player != null && (uuid == null || Survival.isHidden(uuid))) {
            Werewolf w = Werewolf.get();
            if (w != null && w.config().debug && System.currentTimeMillis() - mind.sightLogMillis > 1000) {
                mind.sightLogMillis = System.currentTimeMillis();
                w.log("sight: player found but %s", uuid == null ? "no uuid" : "hidden");
            }
        }
        Vector3d eye = WolfSenses.position(store, wolf), body = player == null ? null : WolfSenses.position(store,
                player);
        if (eye != null && body != null && uuid != null && !Survival.isHidden(uuid)) {
            eye.y += WolfSenses.eyeHeight(store, wolf);
            Vector3d chest = new Vector3d(body.x, body.y + 1.0, body.z);
            distance = eye.distance(chest);
            double angle = WolfSenses.angleTo(WolfSenses.headYaw(store, wolf), chest.x - eye.x, chest.z - eye.z);
            in = angle <= cones.focusedAngle() / 2 && distance <= cones.focusedRange() ? "Focused"
                    : angle <= cones.mainAngle() / 2 && distance <= cones.mainRange() ? "Main"
                    : angle <= cones.peripheralAngle() / 2 && distance <= cones.peripheralRange() ? "Peripheral" : "";
            String coneBeforeSight = in;
            boolean los = !in.isEmpty() && lineOfSight(wolf, player, eye, body, support, store, cones);
            if (distance <= cones.mainRange()) {
                mind.rayFrom = new Vector3d(eye);
                mind.rayTo = new Vector3d(chest);
                mind.rayClear = !in.isEmpty() ? los : lineOfSight(wolf, player, eye, body, support, store, cones);
            }
            if (!los) in = "";
            Werewolf w = Werewolf.get();
            if (w != null && w.config().debug && distance < 20
                    && System.currentTimeMillis() - mind.sightLogMillis > 1000) {
                mind.sightLogMillis = System.currentTimeMillis();
                w.log("sight: player %.1f blocks, angle %.0f deg, head yaw %.0f, cone %s, line of sight %s, light %d",
                        distance, Math.toDegrees(angle),
                        Math.toDegrees(WolfSenses.headYaw(store,
                                wolf)), coneBeforeSight.isEmpty() ? "none" : coneBeforeSight, los, WolfSenses.light(store, chest));
            }
            if (!in.isEmpty()) {
                mind.light = WolfSenses.light(store, chest);
                mind.torch = Survival.torchLit(uuid);
                double seen = cones.darkVisibility() + (1 - cones.darkVisibility()) * mind.light / 15.0;
                if (mind.torch) seen = Math.max(seen, cones.torchVisibility());
                if (WolfSenses.crouching(store, player)) seen *= cones.crouchMultiplier();
                double range = in.equals("Focused") ? cones.focusedRange() : in.equals("Main") ? cones.mainRange() : cones.peripheralRange();
                gain = seen * (1 - 0.6 * distance / range);
                mind.lastSeen = body;
                mind.lastSeenMillis = System.currentTimeMillis();
            }
        }
        mind.inCone = in;
        mind.focused = step(mind.focused, in.equals("Focused") ? cones.focusedFill() * gain : 0, cones.drain(), dt);
        mind.main = step(mind.main, in.equals("Focused") || in.equals("Main") ? cones.mainFill() * gain : 0,
                cones.drain(), dt);
        mind.peripheral = step(mind.peripheral, !in.isEmpty() ? cones.peripheralFill() * gain : 0, cones.drain(), dt);
    }

    private static double step(double meter, double fill, double drain, double dt) {
        return Math.max(0, Math.min(1, fill > 0 ? meter + fill * dt : meter - drain * dt));
    }

    @Override
    public InfoProvider getSensorInfo() {
        return target;
    }
}
