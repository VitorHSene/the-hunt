package com.sene.vitor.npcailab.werewolf;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.npc.components.NPCComponent;
import com.hypixel.hytale.server.npc.corecomponents.entity.SensorEntityBase;
import com.hypixel.hytale.server.npc.instructions.Instruction;
import com.hypixel.hytale.server.npc.role.Role;
import com.hypixel.hytale.server.npc.util.IAnnotatedComponent;
import com.hypixel.hytale.server.npc.util.IAnnotatedComponentCollection;
import com.sene.vitor.npcailab.corecomponents.vision.EntityFilterViewCone;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lists the vision sensors in a wolf role (range, view angle, cone) for the debug draw and commands.
 * The engine keeps those fields private, so they are read by reflection and cached per role.
 */
public final class WolfEyes {

    public record Eye(String tag, double range, double sectorDegrees, EntityFilterViewCone cone) {}

    private static final Map<Role, List<Eye>> CACHE = new ConcurrentHashMap<>();
    private static final Field RANGE = field("range"), VIEW_ANGLE = field("visViewAngle");

    private WolfEyes() {}

    public static List<Eye> of(Store<EntityStore> store, Ref<EntityStore> npc) {
        NPCComponent c = store.getComponent(npc, NPCComponent.getComponentType());
        Role role = c == null ? null : c.getRole();
        if (role == null) return List.of();
        return CACHE.computeIfAbsent(role, r -> {
            List<Eye> eyes = new ArrayList<>();
            walk(r.getRootInstruction(), "", eyes);
            return eyes;
        });
    }

    private static void walk(IAnnotatedComponent c, String tag, List<Eye> out) {
        if (c == null) return;
        if (c instanceof Instruction i && i.getDebugTag() != null) tag = i.getDebugTag();
        if (c instanceof SensorEntityBase s && RANGE != null && VIEW_ANGLE != null) {
            try {
                out.add(new Eye(tag, RANGE.getDouble(s), Math.toDegrees(VIEW_ANGLE.getFloat(s)), cone(s)));
            } catch (IllegalAccessException ignored) {
            }
        }
        if (c instanceof IAnnotatedComponentCollection col) for (int k = 0; k < col.componentCount(); k++) walk(col.getComponent(k), tag, out);
    }

    private static EntityFilterViewCone cone(IAnnotatedComponent c) {
        if (c instanceof EntityFilterViewCone v) return v;
        if (c instanceof IAnnotatedComponentCollection col)
            for (int k = 0; k < col.componentCount(); k++) {
                EntityFilterViewCone v = cone(col.getComponent(k));
                if (v != null) return v;
            }
        return null;
    }

    private static Field field(String name) {
        try {
            Field f = SensorEntityBase.class.getDeclaredField(name);
            f.setAccessible(true);
            return f;
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }
}
