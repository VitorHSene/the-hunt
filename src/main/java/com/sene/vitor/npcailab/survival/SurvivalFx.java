package com.sene.vitor.npcailab.survival;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.math.vector.Rotation3f;
import com.hypixel.hytale.protocol.Color;
import com.hypixel.hytale.protocol.SoundCategory;
import com.hypixel.hytale.protocol.packets.interface_.EventTitleStyle;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.asset.type.soundevent.config.SoundEvent;
import com.hypixel.hytale.server.core.modules.entity.EntityModule;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.teleport.Teleport;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.ParticleUtil;
import com.hypixel.hytale.server.core.universe.world.SoundUtil;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.core.util.EventTitleUtil;
import com.sene.vitor.npcailab.survival.MapLayout.Spot;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.List;

final class SurvivalFx {

    private SurvivalFx() {}

    static Vector3d position(Store<EntityStore> store, Ref<EntityStore> ref) {
        TransformComponent t = store.getComponent(ref, TransformComponent.getComponentType());
        return t == null ? null : new Vector3d(t.getPosition());
    }

    static double distanceTo(Store<EntityStore> store, Ref<EntityStore> ref, Spot s) {
        Vector3d p = position(store, ref);
        return p == null ? Double.MAX_VALUE : s.distanceTo(p.x, p.y, p.z);
    }

    static void teleport(Store<EntityStore> store, Ref<EntityStore> ref, World w, double x, double y, double z,
            float yaw, float pitch) {
        store.putComponent(ref, Teleport.getComponentType(),
                Teleport.createForPlayer(w, new Vector3d(x, y, z), new Rotation3f(pitch, yaw, 0f)));
    }

    static void title(PlayerRef playerRef, Message primary, Message secondary, boolean major) {
        EventTitleUtil.showEventTitleToPlayer(playerRef, primary, secondary,
                major ? EventTitleStyle.Major : EventTitleStyle.Default,
                null, EventTitleUtil.DEFAULT_DURATION, EventTitleUtil.DEFAULT_FADE_DURATION, EventTitleUtil.DEFAULT_FADE_DURATION);
    }

    static void sound(Store<EntityStore> store, String id, Vector3d at) {
        if (id == null || id.isBlank()) return;
        int index = SoundEvent.getAssetMap().getIndex(id);
        if (index < 0) return;
        SoundUtil.playSoundEvent3d(index, SoundCategory.SFX, at.x, at.y, at.z, store);
    }

    static void particle(Store<EntityStore> store, String system, Vector3d at, Color color, double range) {
        if (system == null || system.isBlank()) return;
        List<Ref<EntityStore>> viewers = new ArrayList<>();
        store.getResource(EntityModule.get().getPlayerSpatialResourceType()).getSpatialStructure().collect(at, range,
                viewers);
        if (!viewers.isEmpty()) ParticleUtil.spawnParticleEffect(system, at, 0f, 0f, 0f, 1f, color, viewers, store);
    }

    static Color color(String hex) {
        int rgb = Integer.parseInt(hex.trim().replace("#", ""), 16);
        return new Color((byte) (rgb >> 16), (byte) (rgb >> 8), (byte) rgb);
    }

    static double radius(Spot s, double fallback) {
        return s.radius > 0 ? s.radius : fallback;
    }
}
