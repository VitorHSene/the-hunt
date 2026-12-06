package com.sene.vitor.npcailab.werewolf;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.Color;
import com.hypixel.hytale.server.core.modules.entity.component.HeadRotation;
import com.hypixel.hytale.server.core.modules.entity.component.ModelComponent;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.ParticleUtil;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.sene.vitor.npcailab.corecomponents.vision.ViewCone;
import com.sene.vitor.npcailab.hearing.NoiseMemory;
import com.sene.vitor.npcailab.nav.WalkGrid;
import com.sene.vitor.npcailab.scent.ScentTrails;
import com.sene.vitor.npcailab.werewolf.director.Director;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

final class WolfDebugDraw {

    private static final Color FOCUSED = new Color((byte) 255, (byte) 40, (byte) 40), MAIN = new Color((byte) 255, (byte) 150, (byte) 20),
            PERIPHERAL = new Color((byte) 255, (byte) 225, (byte) 60), CLOSE = new Color((byte) 255, (byte) 110, (byte) 190),
            GAZE = new Color((byte) 255, (byte) 255, (byte) 255), CLEAR = new Color((byte) 60, (byte) 255, (byte) 90),
            BLOCKED = new Color((byte) 110, (byte) 110, (byte) 110), ROUTE = new Color((byte) 40, (byte) 230, (byte) 255),
            SEARCH = new Color((byte) 255, (byte) 60, (byte) 230), NOISE = new Color((byte) 60, (byte) 110, (byte) 255),
            SCENT = new Color((byte) 120, (byte) 255, (byte) 60), OTHER = new Color((byte) 230, (byte) 230, (byte) 230), HINT = new Color((byte) 170, (byte) 70, (byte) 255);

    private final Set<UUID> viewers = ConcurrentHashMap.newKeySet();

    boolean toggle(UUID player) {
        if (viewers.remove(player)) return false;
        viewers.add(player);
        return true;
    }

    void draw(Werewolf wolf, Store<EntityStore> store, Ref<EntityStore> ref, WolfMind mind) {
        if (viewers.isEmpty()) return;
        List<Ref<EntityStore>> eyes = new ArrayList<>();
        for (UUID u : viewers) {
            PlayerRef p = Universe.get().getPlayer(u);
            Ref<EntityStore> r = p == null ? null : p.getReference();
            if (r != null && r.isValid() && r.getStore() == store) eyes.add(r);
        }
        if (eyes.isEmpty()) return;
        String particle = wolf.config().debugParticle;
        TransformComponent t = store.getComponent(ref, TransformComponent.getComponentType());
        HeadRotation head = store.getComponent(ref, HeadRotation.getComponentType());
        if (t == null || head == null) return;
        Vector3d feet = new Vector3d(t.getPosition());
        float yaw = head.getRotation().yaw(), pitch = head.getRotation().pitch();
        Vector3d eye = new Vector3d(feet.x, feet.y + ModelComponent.getEyeHeight(ref, store), feet.z);
        WerewolfConfig cfg = wolf.config();
        Dots dots = new Dots(particle, eyes, store);

        double gazeLength = 0;
        for (WolfEyes.Eye e : WolfEyes.of(store, ref)) {
            String m = meterOf(e.tag());
            Color c = dim(colorOf(m), m == null ? 1 : mind.meter(m));
            if (e.cone() == null) {
                dots.sector(feet.x, feet.y + 1.0, feet.z, yaw, e.sectorDegrees() <= 0 ? 360 : e.sectorDegrees(), e.range(), c);
                continue;
            }
            float p = e.cone().usesHeadPitch() ? pitch : 0f;
            if (e.cone().cone().horizontal() >= 360) dots.sphere(eye, e.range(), cfg.debugConeDotSpacing, c);
            else dots.cone(eye, e.cone().cone(), e.range(), yaw, p, cfg.debugConeRings, cfg.debugConeDotSpacing, c);
            gazeLength = Math.max(gazeLength, e.range());
        }
        if (gazeLength > 0) {
            double[] g = ViewCone.direction(0, 0, yaw, pitch);
            dots.line(eye, new Vector3d(eye.x + g[0] * gazeLength, eye.y + g[1] * gazeLength, eye.z + g[2] * gazeLength), cfg.debugConeDotSpacing, GAZE);
        }
        if (mind.rayFrom != null && mind.rayTo != null) dots.line(mind.rayFrom, mind.rayTo, 0.5, mind.rayClear ? CLEAR : BLOCKED);

        WalkGrid grid = wolf.nav().grid();
        int[] cells = mind.routeCells;
        if (grid != null && cells != null) {
            for (int i = Math.max(0, mind.routeIndex); i < Math.min(cells.length, mind.routeIndex + 40); i++)
                dots.at(grid.x(cells[i]) + 0.5, grid.y(cells[i]) + 0.3, grid.z(cells[i]) + 0.5, ROUTE);
        }
        if (mind.searchAt != null) dots.ring(mind.searchAt.x, mind.searchAt.y + 0.3, mind.searchAt.z, 0.8, SEARCH);

        NoiseMemory.Heard heard = NoiseMemory.peek(ref);
        if (heard == null) heard = NoiseMemory.lastTaken(ref);
        if (heard != null && System.currentTimeMillis() - heard.heardAtMillis() < 15000) {
            Vector3d n = heard.estimatedPosition();
            dots.ring(n.x, n.y + 0.3, n.z, Math.max(0.5, heard.uncertainty()), NOISE);
            dots.at(n.x, n.y + 0.3, n.z, NOISE);
        }
        String world = store.getExternalData().getWorld().getName();
        for (var s : ScentTrails.fresh(world, wolf.config().debugScentSeconds)) {
            if (s.position().distance(feet) < 24) dots.at(s.position().x, s.position().y + 0.2, s.position().z, SCENT);
        }
        Director.Hint hint = wolf.director().hint();
        if (hint != null && hint.radius() > 0) dots.ring(hint.at().x, hint.at().y + 0.3, hint.at().z, hint.radius(), HINT);
    }

    static String meterOf(String tag) {
        for (String m : new String[]{"Focused", "Main", "Peripheral", "Close"}) if (tag.contains(m)) return m;
        return null;
    }

    private static Color colorOf(String meter) {
        if (meter == null) return OTHER;
        return switch (meter) {
            case "Focused" -> FOCUSED;
            case "Main" -> MAIN;
            case "Close" -> CLOSE;
            default -> PERIPHERAL;
        };
    }

    private static Color dim(Color c, double meter) {
        double k = 0.35 + 0.65 * Math.max(0, Math.min(1, meter));
        return new Color((byte) ((c.red & 0xFF) * k), (byte) ((c.green & 0xFF) * k), (byte) ((c.blue & 0xFF) * k));
    }

    private record Dots(String particle, List<Ref<EntityStore>> eyes, Store<EntityStore> store) {

        void at(double x, double y, double z, Color color) {
            ParticleUtil.spawnParticleEffect(particle, new Vector3d(x, y, z), 0f, 0f, 0f, 1f, color, eyes, store);
        }

        void line(Vector3d a, Vector3d b, double step, Color color) {
            int n = Math.max(1, (int) Math.ceil(a.distance(b) / step));
            for (int i = 0; i <= n; i++) {
                double k = (double) i / n;
                at(a.x + (b.x - a.x) * k, a.y + (b.y - a.y) * k, a.z + (b.z - a.z) * k, color);
            }
        }

        void sector(double x, double y, double z, float yaw, double widthDegrees, double range, Color color) {
            double half = Math.toRadians(Math.min(360, widthDegrees) / 2);
            int arc = Math.max(2, (int) Math.ceil(range * half * 2 / 1.0));
            for (int i = 0; i <= arc; i++) {
                double a = yaw - half + 2 * half * i / arc;
                at(x - Math.sin(a) * range, y, z - Math.cos(a) * range, color);
            }
            if (widthDegrees >= 360) return;
            for (double side : new double[]{-half, half}) {
                double a = yaw + side;
                line(new Vector3d(x, y, z), new Vector3d(x - Math.sin(a) * range, y, z - Math.cos(a) * range), 1.0, color);
            }
        }

        void cone(Vector3d eye, ViewCone cone, double range, float yaw, float pitch, int rings, double spacing, Color color) {
            for (int k = 1; k <= rings; k++) ellipse(eye, cone, range * k / rings, yaw, pitch, spacing, color);
            int steps = Math.max(2, (int) Math.ceil(range / spacing));
            for (int i = 1; i <= steps; i++) {
                double d = range * i / steps, s = cone.scale(d), half = cone.horizontal() / 2 * s;
                for (double[] a : new double[][]{{-half, 0}, {half, 0}, {0, cone.up() * s}, {0, -cone.down() * s}}) along(eye, a[0], a[1], d, yaw, pitch, color);
            }
        }

        private void ellipse(Vector3d eye, ViewCone cone, double d, float yaw, float pitch, double spacing, Color color) {
            double s = cone.scale(d), half = Math.toRadians(cone.horizontal() / 2 * s), up = Math.toRadians(cone.up() * s), down = Math.toRadians(cone.down() * s);
            int n = Math.max(8, (int) Math.ceil(d * Math.PI * (half + (up + down) / 2) / spacing));
            for (int i = 0; i < n; i++) {
                double t = 2 * Math.PI * i / n, sin = Math.sin(t);
                along(eye, Math.toDegrees(half * Math.cos(t)), Math.toDegrees((sin >= 0 ? up : down) * sin), d, yaw, pitch, color);
            }
        }

        private void along(Vector3d eye, double azimuth, double elevation, double d, float yaw, float pitch, Color color) {
            double[] v = ViewCone.direction(azimuth, elevation, yaw, pitch);
            at(eye.x + v[0] * d, eye.y + v[1] * d, eye.z + v[2] * d, color);
        }

        void sphere(Vector3d c, double r, double spacing, Color color) {
            int n = Math.max(12, (int) Math.ceil(2 * Math.PI * r / spacing));
            for (int i = 0; i < n; i++) {
                double a = 2 * Math.PI * i / n, x = Math.cos(a) * r, y = Math.sin(a) * r;
                at(c.x + x, c.y, c.z + y, color);
                at(c.x + x, c.y + y, c.z, color);
                at(c.x, c.y + y, c.z + x, color);
            }
        }

        void ring(double x, double y, double z, double r, Color color) {
            int n = Math.max(6, (int) Math.ceil(2 * Math.PI * r / 1.0));
            for (int i = 0; i < n; i++) {
                double a = 2 * Math.PI * i / n;
                at(x + Math.cos(a) * r, y, z + Math.sin(a) * r, color);
            }
        }
    }
}
