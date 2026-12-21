package com.sene.vitor.npcailab.werewolf;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.entity.movement.MovementStatesComponent;
import com.hypixel.hytale.server.core.modules.entity.component.HeadRotation;
import com.hypixel.hytale.server.core.modules.entity.component.ModelComponent;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.npc.components.NPCComponent;
import com.hypixel.hytale.server.npc.role.support.MarkedEntitySupport;
import org.joml.Vector3d;

import java.util.Arrays;

/** Short descriptions of the wolf's body, target and route for log lines and debug commands. */
final class WolfReport {

    private WolfReport() {}

    static String footsteps(Store<EntityStore> store, Ref<EntityStore> ref) {
        var mc = store.getComponent(ref, ModelComponent.getComponentType());
        if (mc == null) return "no model";
        StringBuilder b = new StringBuilder(mc.getModel().getModelAssetId());
        for (String set : new String[]{"Walk", "Run", "Sprint", "CrouchWalk"}) {
            var s = mc.getModel().getAnimationSetMap().get(set);
            boolean none = s == null || s.getAnimations().length == 0;
            int[] intervals = none ? null : s.getAnimations()[0].toPacket().footstepIntervals;
            boolean silent = intervals == null || intervals.length == 0;
            b.append(' ').append(set).append(' ').append(silent ? "silent" : Arrays.toString(intervals));
        }
        return b.toString();
    }

    static String facing(Store<EntityStore> store, Ref<EntityStore> ref) {
        var head = store.getComponent(ref, HeadRotation.getComponentType());
        TransformComponent body = store.getComponent(ref, TransformComponent.getComponentType());
        double headYaw = head == null ? Double.NaN : Math.toDegrees(head.getRotation().yaw());
        double bodyYaw = body == null ? Double.NaN : Math.toDegrees(body.getRotation().yaw());
        return String.format("head %.0f body %.0f", headYaw, bodyYaw);
    }

    static boolean crouching(Store<EntityStore> store, Ref<EntityStore> ref) {
        var m = store.getComponent(ref, MovementStatesComponent.getComponentType());
        return m != null && m.getMovementStates().crouching;
    }

    static String target(Store<EntityStore> store, Ref<EntityStore> wolf, Vector3d at) {
        var marked = store.getComponent(wolf, MarkedEntitySupport.getComponentType());
        if (marked == null) return "-";
        Ref<EntityStore> t = marked.getMarkedEntityRef(MarkedEntitySupport.DEFAULT_TARGET_SLOT);
        if (t == null || !t.isValid()) return "-";
        Vector3d p = Werewolf.position(store, t);
        PlayerRef player = store.getComponent(t, PlayerRef.getComponentType());
        var npc = store.getComponent(t, NPCComponent.getComponentType());
        String who = player != null ? player.getUsername() : npc != null ? npc.getRoleName() : "entity " + t.getIndex();
        return p == null || at == null ? who : String.format("%s %.1f blocks", who, p.distance(at));
    }

    static String routeProgress(WolfMind mind) {
        int[] cells = mind.routeCells;
        if (cells == null) return "-";
        Vector3d wp = mind.waypoint;
        String toward = wp == null ? "" : String.format(" toward %.1f %.1f %.1f", wp.x, wp.y, wp.z);
        return mind.routeIndex + "/" + cells.length + toward;
    }
}
