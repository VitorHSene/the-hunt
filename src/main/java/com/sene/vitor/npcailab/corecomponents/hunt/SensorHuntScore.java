package com.sene.vitor.npcailab.corecomponents.hunt;

import com.sene.vitor.npcailab.corecomponents.hunt.builders.BuilderSensorHuntScore;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.protocol.MovementStates;
import com.hypixel.hytale.server.core.entity.UUIDComponent;
import com.hypixel.hytale.server.core.entity.movement.MovementStatesComponent;
import com.hypixel.hytale.server.core.modules.entity.EntityModule;
import com.hypixel.hytale.server.core.modules.entity.component.HeadRotation;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entitystats.EntityStatMap;
import com.hypixel.hytale.server.core.modules.entitystats.EntityStatValue;
import com.hypixel.hytale.server.core.modules.entitystats.asset.DefaultEntityStatTypes;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.npc.asset.builder.BuilderSupport;
import com.hypixel.hytale.server.npc.corecomponents.SensorBase;
import com.hypixel.hytale.server.npc.components.NPCComponent;
import com.hypixel.hytale.server.npc.instructions.ExecutionSupport;
import com.hypixel.hytale.server.npc.sensorinfo.InfoProvider;
import com.hypixel.hytale.server.npc.sensorinfo.PositionProvider;
import com.hypixel.hytale.server.npc.util.NPCPhysicsMath;
import org.joml.Vector3d;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

public class SensorHuntScore extends SensorBase {

    private static final HytaleLogger LOGGER = HytaleLogger.forEnclosingClass();
    private static final Map<Ref<EntityStore>, Long> LAST_LOG = new ConcurrentHashMap<>();

    private final int targetSlot;
    private static final double FLEEING_MARGIN = 0.02;
    private static final double FULL_PACK = 3.0;
    private static final long LOG_EVERY_MILLIS = 1000;
    private static final int LOG_PRUNE_SIZE = 256;
    private static final long FLANK_RESET_MILLIS = 3000;
    private static final double SLOT_REACHED = 1.5;

    private final double minScore;
    private final double maxScore;
    private final double packRange;
    private final double allyRange;
    private final float targetViewAngle;
    private final HuntScore.Weights weights;
    private final boolean debug;
    private final String targetFacing;
    private final PositionProvider positionProvider = new PositionProvider();
    private final String approach;
    private final int minPackmates;
    private final double slotRadius;
    private final double flankTime;
    private double lastDistance = -1;
    private long flankStartMillis;
    private long lastMatchMillis;
    private boolean flankDone;

    public SensorHuntScore(@Nonnull BuilderSensorHuntScore builder, @Nonnull BuilderSupport support) {
        super(builder);
        this.targetSlot = builder.getTargetSlot(support);
        this.minScore = builder.getMinScore(support);
        this.maxScore = builder.getMaxScore(support);
        this.packRange = builder.getPackRange(support);
        this.allyRange = builder.getAllyRange(support);
        this.targetViewAngle = (float) Math.toRadians(builder.getTargetViewAngle(support));
        this.weights = builder.getWeights(support);
        this.debug = builder.isDebug(support);
        this.targetFacing = builder.getTargetFacing(support);
        this.approach = builder.getApproach(support);
        this.minPackmates = builder.getMinPackmates(support);
        this.slotRadius = builder.getSlotRadius(support);
        this.flankTime = builder.getFlankTime(support);
    }

    @Override
    public boolean matches(@Nonnull Ref<EntityStore> ref, @Nonnull ExecutionSupport executionSupport, double dt,
                           @Nonnull Store<EntityStore> store) {
        if (!super.matches(ref, executionSupport, dt, store)) return clear();
        Ref<EntityStore> target = executionSupport.getMarkedEntitySupport().getMarkedEntityRef(targetSlot);
        if (target == null || !target.isValid()) return clear();
        TransformComponent self = store.getComponent(ref, TransformComponent.getComponentType());
        TransformComponent prey = store.getComponent(target, TransformComponent.getComponentType());
        if (self == null || prey == null) return clear();

        Vector3d me = self.getPosition();
        Vector3d it = prey.getPosition();
        boolean seesMe = targetSeesMe(target, it, me, store);
        boolean idle = isIdle(target, store);
        double distance = me.distance(it);
        List<Ref<EntityStore>> mates = packmates(ref, me, store);
        boolean fleeing = lastDistance >= 0 && distance > lastDistance + FLEEING_MARGIN && !idle;
        lastDistance = distance;

        HuntScore factors = new HuntScore(
                seesMe ? 0 : 1,
                hurt(target, store),
                Math.min(1, mates.size() / FULL_PACK),
                alliesNear(target, it, store) == 0 ? 1 : 0,
                fleeing ? 1 : 0,
                seesMe && idle ? 1 : 0);
        double score = factors.score(weights);
        boolean facingOk = switch (targetFacing) {
            case "Away" -> !seesMe;
            case "Toward" -> seesMe;
            default -> true;
        };
        boolean matched = facingOk && score >= minScore && score <= maxScore && mates.size() >= minPackmates;

        if (debug) logRating(ref, store, score, mates.size(), factors);
        if (!matched) return clear();
        if (approach.equals("Flank")) {
            Vector3d slot = flankSlot(ref, me, it, mates, store);
            if (slot == null) return clear();
            positionProvider.setTarget(slot);
            return true;
        }
        positionProvider.setTarget(new Vector3d(it));
        return true;
    }

    private static void logRating(Ref<EntityStore> ref, Store<EntityStore> store, double score, int mates,
                                  HuntScore factors) {
        long now = System.currentTimeMillis();
        Long last = LAST_LOG.get(ref);
        if (last != null && now - last < LOG_EVERY_MILLIS) return;
        if (LAST_LOG.size() > LOG_PRUNE_SIZE) LAST_LOG.keySet().removeIf(r -> !r.isValid());
        LAST_LOG.put(ref, now);
        NPCComponent npc = store.getComponent(ref, NPCComponent.getComponentType());
        LOGGER.at(Level.INFO).log("[NpcAiLab] hunt: %s rates its target %.2f with %d packmate(s) (%s)",
                npc == null ? "?" : npc.getRoleName(), score, mates, factors.describe());
    }

    private boolean clear() {
        positionProvider.clear();
        return false;
    }

    private boolean targetSeesMe(Ref<EntityStore> target, Vector3d it, Vector3d me, Store<EntityStore> store) {
        HeadRotation head = store.getComponent(target, HeadRotation.getComponentType());
        if (head == null) return true;
        return NPCPhysicsMath.inViewSector(it.x, it.z, head.getRotation().yaw(), targetViewAngle, me.x, me.z);
    }

    private static boolean isIdle(Ref<EntityStore> target, Store<EntityStore> store) {
        MovementStatesComponent movement = store.getComponent(target, MovementStatesComponent.getComponentType());
        if (movement == null) return false;
        MovementStates s = movement.getMovementStates();
        return s.idle || s.horizontalIdle;
    }

    private static double hurt(Ref<EntityStore> target, Store<EntityStore> store) {
        EntityStatMap stats = store.getComponent(target, EntityStatMap.getComponentType());
        if (stats == null) return 0;
        EntityStatValue health = stats.get(DefaultEntityStatTypes.getHealth());
        if (health == null || health.getMax() <= 0) return 0;
        return 1 - Math.max(0, Math.min(1, health.get() / health.getMax()));
    }

    private List<Ref<EntityStore>> packmates(Ref<EntityStore> self, Vector3d me, Store<EntityStore> store) {
        List<Ref<EntityStore>> mates = new ArrayList<>();
        NPCComponent selfNpc = store.getComponent(self, NPCComponent.getComponentType());
        if (selfNpc == null) return mates;
        List<Ref<EntityStore>> near = new ArrayList<>();
        store.getResource(EntityModule.get().getEntitySpatialResourceType())
                .getSpatialStructure().collect(me, packRange, near);
        for (Ref<EntityStore> other : near) {
            if (other.equals(self) || !other.isValid()) continue;
            NPCComponent npc = store.getComponent(other, NPCComponent.getComponentType());
            if (npc != null && selfNpc.getRoleName().equals(npc.getRoleName())) mates.add(other);
        }
        return mates;
    }

    private Vector3d flankSlot(Ref<EntityStore> self, Vector3d me, Vector3d it, List<Ref<EntityStore>> mates,
                               Store<EntityStore> store) {
        long now = System.currentTimeMillis();
        if (now - lastMatchMillis > FLANK_RESET_MILLIS) {
            flankStartMillis = now;
            flankDone = false;
        }
        lastMatchMillis = now;
        if (flankDone) return null;
        if (now - flankStartMillis > flankTime * 1000) {
            flankDone = true;
            return null;
        }

        List<Ref<EntityStore>> pack = new ArrayList<>(mates);
        pack.add(self);
        pack.sort(Comparator.comparing(r -> uuidOf(r, store)));
        int index = pack.indexOf(self);
        int size = pack.size();

        double cx = 0;
        double cz = 0;
        for (Ref<EntityStore> member : pack) {
            TransformComponent t = store.getComponent(member, TransformComponent.getComponentType());
            Vector3d p = t == null ? me : t.getPosition();
            cx += p.x / size;
            cz += p.z / size;
        }
        double packSide = Math.atan2(cz - it.z, cx - it.x);
        double spread = Math.PI * 2 / size;
        double angle = packSide + (index - (size - 1) / 2.0) * spread;
        Vector3d slot = new Vector3d(it.x + Math.cos(angle) * slotRadius, it.y, it.z + Math.sin(angle) * slotRadius);
        if (Math.hypot(me.x - slot.x, me.z - slot.z) < SLOT_REACHED) {
            flankDone = true;
            return null;
        }
        return slot;
    }

    private static String uuidOf(Ref<EntityStore> ref, Store<EntityStore> store) {
        UUIDComponent id = store.getComponent(ref, UUIDComponent.getComponentType());
        return id == null ? "" : id.getUuid().toString();
    }

    private int alliesNear(Ref<EntityStore> target, Vector3d it, Store<EntityStore> store) {
        List<Ref<EntityStore>> near = new ArrayList<>();
        store.getResource(EntityModule.get().getPlayerSpatialResourceType())
                .getSpatialStructure().collect(it, allyRange, near);
        int count = 0;
        for (Ref<EntityStore> other : near) {
            if (!other.equals(target) && other.isValid()) count++;
        }
        return count;
    }

    @Override
    public InfoProvider getSensorInfo() {
        return positionProvider;
    }
}
