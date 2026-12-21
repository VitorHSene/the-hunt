package com.sene.vitor.npcailab.corecomponents.vision;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.server.core.modules.entity.component.HeadRotation;
import com.hypixel.hytale.server.core.modules.entity.component.ModelComponent;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.npc.asset.builder.BuilderSupport;
import com.hypixel.hytale.server.npc.components.NPCComponent;
import com.hypixel.hytale.server.npc.corecomponents.EntityFilterBase;
import com.hypixel.hytale.server.npc.instructions.ExecutionSupport;
import com.hypixel.hytale.server.npc.instructions.Instruction;
import com.hypixel.hytale.server.npc.role.RoleDebugFlags;
import com.hypixel.hytale.server.npc.util.IAnnotatedComponent;
import com.sene.vitor.npcailab.Perf;
import com.sene.vitor.npcailab.corecomponents.vision.builders.BuilderEntityFilterViewCone;
import org.joml.Vector3d;

import java.util.logging.Level;
import javax.annotation.Nonnull;

/**
 * An NPC entity filter that passes only targets inside a ViewCone from the head's yaw and pitch.
 * It checks the target's head, then its chest, so someone half behind cover still counts. The
 * engine's own cone checks only a flat slice.
 */
public class EntityFilterViewCone extends EntityFilterBase {

    private static final HytaleLogger LOGGER = HytaleLogger.forEnclosingClass();
    private static final double CHEST = 0.6;

    private final ViewCone cone;
    private final boolean useHeadPitch;
    private String tag;
    private int lastTarget = -1;
    private boolean lastInside;

    public EntityFilterViewCone(@Nonnull BuilderEntityFilterViewCone builder, @Nonnull BuilderSupport support) {
        this.cone = builder.getCone(support);
        this.useHeadPitch = builder.isUseHeadPitch(support);
    }

    public ViewCone cone() { return cone; }

    public boolean usesHeadPitch() { return useHeadPitch; }

    @Override
    public boolean matchesEntity(@Nonnull Ref<EntityStore> ref, @Nonnull Ref<EntityStore> target,
            @Nonnull ExecutionSupport support, @Nonnull Store<EntityStore> store) {
        long started = Perf.start();
        boolean result = evaluate(ref, target, support, store);
        Perf.stop("ViewCone", started);
        return result;
    }

    private boolean evaluate(@Nonnull Ref<EntityStore> ref, @Nonnull Ref<EntityStore> target,
            @Nonnull ExecutionSupport support, @Nonnull Store<EntityStore> store) {
        TransformComponent self = store.getComponent(ref, TransformComponent.getComponentType());
        HeadRotation head = store.getComponent(ref, HeadRotation.getComponentType());
        TransformComponent other = store.getComponent(target, TransformComponent.getComponentType());
        if (self == null || head == null || other == null) return false;
        Vector3d p = self.getPosition(), q = other.getPosition();
        double eye = ModelComponent.getEyeHeight(ref, store), targetEye = ModelComponent.getEyeHeight(target, store);
        float yaw = head.getRotation().yaw(), pitch = useHeadPitch ? head.getRotation().pitch() : 0f;
        double dx = q.x - p.x, dz = q.z - p.z, dy = q.y - p.y - eye;
        ViewCone.Angles headAt = ViewCone.angles(dx, dy + targetEye, dz, yaw, pitch);
        boolean inside = cone.contains(headAt);
        ViewCone.Angles chestAt = headAt;
        if (!inside) inside = cone.contains(chestAt = ViewCone.angles(dx, dy + targetEye * CHEST, dz, yaw, pitch));
        if ((target.getIndex() != lastTarget || inside != lastInside)
                && support.getDebugSupport().isDebugFlagSet(RoleDebugFlags.VisSensorRanges)) {
            ViewCone.Angles a = inside ? (cone.contains(headAt) ? headAt : chestAt) : headAt;
            double s = cone.scale(a.distance());
            LOGGER.at(Level.INFO).log("viewcone %s: %s %s, az %.0f el %.0f at %.1f b (ellipse %.0f wide, "
                    + "%.0f up, %.0f down), head yaw %.0f pitch %.0f",
                    tag(), name(store, target), inside ? "IN" : "OUT", a.azimuth(), a.elevation(), a.distance(),
                    cone.horizontal() >= 360 ? 360 : cone.horizontal() * s, cone.up() * s, cone.down() * s, Math.toDegrees(yaw), Math.toDegrees(pitch));
        }
        lastTarget = target.getIndex();
        lastInside = inside;
        return inside;
    }

    @Override
    public int cost() {
        return HIGH_COST;
    }

    private String tag() {
        if (tag == null) {
            tag = "?";
            for (IAnnotatedComponent c = getParent(); c != null; c = c.getParent())
                if (c instanceof Instruction i && i.getDebugTag() != null) {
                    tag = i.getDebugTag();
                    break;
                }
        }
        return tag;
    }

    private static String name(Store<EntityStore> store, Ref<EntityStore> target) {
        PlayerRef player = store.getComponent(target, PlayerRef.getComponentType());
        if (player != null) return player.getUsername();
        NPCComponent npc = store.getComponent(target, NPCComponent.getComponentType());
        return npc != null ? npc.getRoleName() : "entity " + target.getIndex();
    }
}
