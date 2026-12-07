package com.sene.vitor.npcailab.survival;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.Color;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.ParticleUtil;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.sene.vitor.npcailab.survival.MapLayout.Spot;
import com.sene.vitor.npcailab.survival.MapLayout.Type;
import org.joml.Vector3d;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

final class SpotOverlay {

    private final SurvivalMode mode;
    private final Set<UUID> viewers = ConcurrentHashMap.newKeySet();

    SpotOverlay(SurvivalMode mode) {
        this.mode = mode;
    }

    void remove(UUID uuid) {
        viewers.remove(uuid);
    }

    boolean isEmpty() {
        return viewers.isEmpty();
    }

    private static final Map<Type, Color> TYPE_COLOR = Map.of(
            Type.hide, new Color((byte) 60, (byte) 140, (byte) 255),
            Type.key, new Color((byte) 255, (byte) 215, (byte) 0),
            Type.throwable, new Color((byte) 255, (byte) 140, (byte) 40),
            Type.food, new Color((byte) 120, (byte) 220, (byte) 60),
            Type.bats, new Color((byte) 170, (byte) 60, (byte) 220),
            Type.start, new Color((byte) 255, (byte) 255, (byte) 255),
            Type.lobby, new Color((byte) 160, (byte) 160, (byte) 160),
            Type.secret, new Color((byte) 0, (byte) 255, (byte) 220),
            Type.door, new Color((byte) 255, (byte) 40, (byte) 40),
            Type.den, new Color((byte) 120, (byte) 0, (byte) 0));

    boolean toggle(UUID uuid) {
        if (viewers.remove(uuid)) {
            SurvivalMode.PlayerState ps = mode.existingState(uuid);
            if (ps != null && ps.hud != null) ps.hud.debug("");
            mode.onWorld(() -> {
                PlayerRef p = Universe.get().getPlayer(uuid);
                SurvivalMode.PlayerState s = mode.existingState(uuid);
                if (p != null && s != null && s.hud != null && mode.match().player() != uuid
                        && p.getReference() != null) {
                    Player player = p.getReference().getStore().getComponent(p.getReference(),
                            Player.getComponentType());
                    if (player != null) player.getHudManager().removeCustomHud(p, SurvivalHud.KEY);
                    s.hud = null;
                }
            });
            return false;
        }
        viewers.add(uuid);
        return true;
    }

    void draw(World w, Store<EntityStore> store) {
        for (UUID uuid : viewers) {
            PlayerRef p = Universe.get().getPlayer(uuid);
            Ref<EntityStore> ref = p == null ? null : p.getReference();
            if (ref == null || !ref.isValid() || !w.getWorldConfig().getUuid().equals(p.getWorldUuid())) continue;
            Vector3d pos = SurvivalFx.position(store, ref);
            if (pos == null) continue;
            List<Spot> near = mode.layout().spots.stream().filter(s -> s.distanceTo(pos.x, pos.y,
                    pos.z) <= mode.config().overlayRange)
                    .sorted(Comparator.comparingDouble(s -> s.distanceTo(pos.x, pos.y, pos.z))).toList();
            List<Ref<EntityStore>> viewer = List.of(ref);
            for (Spot s : near) {
                ParticleUtil.spawnParticleEffect(mode.config().overlayParticle, new Vector3d(s.x, s.y + 0.8, s.z), 0f,
                        0f, 0f, 1f,
                        TYPE_COLOR.get(s.type), viewer, store);
            }
            StringBuilder sb = new StringBuilder();
            Ref<EntityStore> h = mode.hunterBrain().hunter();
            Vector3d hp = h != null && h.isValid() ? SurvivalFx.position(store, h) : null;
            sb.append(hp == null ? "Hunter: not spawned\n" : String.format("Hunter: %.0f %.0f %.0f, %.0fm away%n",
                    hp.x, hp.y, hp.z, hp.distance(pos)));
            if (hp != null) ParticleUtil.spawnParticleEffect(mode.config().overlayParticle,
                    new Vector3d(hp.x, hp.y + 2.5, hp.z), 0f, 0f, 0f, 1f,
                    TYPE_COLOR.get(Type.den), viewer, store);
            sb.append("Survival layout, ").append(near.size()).append(" spots "
                    + "within ").append((int) mode.config().overlayRange).append(" (nearest first):\n");
            for (Spot s : near.subList(0, Math.min(14, near.size()))) {
                sb.append(String.format("%-9s %-9s %4.1fm  %.0f %.0f %.0f%n", s.type, s.kind,
                        s.distanceTo(pos.x, pos.y, pos.z), s.x, s.y, s.z));
            }
            SurvivalMode.PlayerState ps = mode.state(uuid);
            if (ps.hud == null) {
                ps.hud = new SurvivalHud(p);
                Player player = store.getComponent(ref, Player.getComponentType());
                if (player != null) player.getHudManager().addCustomHud(p, ps.hud);
            }
            for (Survival.DebugSource source : Survival.debugSources()) {
                String more = source.lines(store, ref, pos);
                if (more != null && !more.isEmpty()) sb.append(more).append('\n');
            }
            ps.hud.debug(sb.toString());
        }
    }
}
