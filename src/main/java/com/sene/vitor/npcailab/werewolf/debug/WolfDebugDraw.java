package com.sene.vitor.npcailab.werewolf.debug;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.Color;
import com.hypixel.hytale.protocol.DebugShape;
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
import com.sene.vitor.npcailab.werewolf.Suspicion;
import com.sene.vitor.npcailab.werewolf.Werewolf;
import com.sene.vitor.npcailab.werewolf.WerewolfConfig;
import com.sene.vitor.npcailab.werewolf.WolfEyes;
import com.sene.vitor.npcailab.werewolf.WolfMind;
import com.sene.vitor.npcailab.werewolf.director.Director;
import org.joml.Matrix4d;
import org.joml.Vector3d;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class WolfDebugDraw {

    private static final Color FOCUSED = new Color((byte) 255, (byte) 40, (byte) 40), MAIN = new Color((byte) 255,
            (byte) 150, (byte) 20),
            PERIPHERAL = new Color((byte) 255, (byte) 225, (byte) 60), CLOSE = new Color((byte) 255, (byte) 110,
                    (byte) 190),
            GAZE = new Color((byte) 255, (byte) 255, (byte) 255), CLEAR = new Color((byte) 60, (byte) 255, (byte) 90),
            BLOCKED = new Color((byte) 110, (byte) 110, (byte) 110), ROUTE = new Color((byte) 40, (byte) 230,
                    (byte) 255),
            SEARCH = new Color((byte) 255, (byte) 60, (byte) 230), NOISE = new Color((byte) 60, (byte) 110, (byte) 255),
            SCENT = new Color((byte) 120, (byte) 255, (byte) 60), OTHER = new Color((byte) 230, (byte) 230,
                    (byte) 230), SUSPICION = new Color((byte) 255, (byte) 120, (byte) 0), HINT = new Color((byte) 170, (byte) 70, (byte) 255);

    private final Set<UUID> viewers = ConcurrentHashMap.newKeySet(), logged = ConcurrentHashMap.newKeySet();

    public boolean toggle(PlayerRef player) {
        logged.remove(player.getUuid());
        if (viewers.remove(player.getUuid())) {
            DebugShapes.clear(List.of(player));
            return false;
        }
        viewers.add(player.getUuid());
        return true;
    }

    public void draw(Werewolf wolf, Store<EntityStore> store, Ref<EntityStore> ref, WolfMind mind) {
        if (viewers.isEmpty()) return;
        List<PlayerRef> players = new ArrayList<>();
        List<Ref<EntityStore>> eyes = new ArrayList<>();
        for (UUID u : viewers) {
            PlayerRef p = Universe.get().getPlayer(u);
            Ref<EntityStore> r = p == null ? null : p.getReference();
            if (r != null && r.isValid() && r.getStore() == store) {
                players.add(p);
                eyes.add(r);
            }
        }
        if (players.isEmpty()) return;
        TransformComponent t = store.getComponent(ref, TransformComponent.getComponentType());
        HeadRotation head = store.getComponent(ref, HeadRotation.getComponentType());
        if (t == null || head == null) return;
        WerewolfConfig cfg = wolf.config();
        Set<String> layers = Set.of(cfg.debugLayers.replace(" ", "").split(","));
        Shapes shapes = null;
        Pen pen;
        if (cfg.debugStyle.equalsIgnoreCase("particles")) pen = new Dots(cfg.debugParticle, eyes, store,
                cfg.debugConeRings, cfg.debugConeDotSpacing);
        else {
            if (cfg.debugClearEachRefresh) DebugShapes.clear(players);
            pen = shapes = new Shapes(new DebugShapes(players), cfg);
        }

        Vector3d feet = new Vector3d(t.getPosition());
        float yaw = head.getRotation().yaw(), pitch = head.getRotation().pitch();
        Vector3d eye = new Vector3d(feet.x, feet.y + ModelComponent.getEyeHeight(ref, store), feet.z);

        double gazeLength = 0;
        for (WolfEyes.Eye e : WolfEyes.of(store, ref)) {
            String m = meterOf(e.tag());
            if (!layers.contains(m == null ? "other" : m.toLowerCase())) continue;
            Color c = colorOf(m);
            double meter = m == null ? 1 : mind.meter(m);
            if (e.cone() == null) {
                pen.flatSector(new Vector3d(feet.x, feet.y + 1.0, feet.z), yaw,
                        e.sectorDegrees() <= 0 ? 360 : e.sectorDegrees(), e.range(), c, meter);
                continue;
            }
            float p = e.cone().usesHeadPitch() ? pitch : 0f;
            if (e.cone().cone().horizontal() >= 360) pen.ball(eye, e.range(), c, meter);
            else pen.beam(eye, e.cone().cone(), e.range(), yaw, p, c, meter);
            gazeLength = Math.max(gazeLength, e.range());
        }
        if (gazeLength > 0 && layers.contains("gaze")) pen.gaze(eye, ViewCone.direction(0, 0, yaw, pitch), gazeLength,
                GAZE);
        if (mind.rayFrom != null && mind.rayTo != null && layers.contains("ray")) pen.line(mind.rayFrom, mind.rayTo,
                mind.rayClear ? CLEAR : BLOCKED);

        WalkGrid grid = wolf.nav().grid();
        int[] cells = mind.routeCells;
        if (grid != null && cells != null && layers.contains("route")) {
            Vector3d last = null;
            for (int i = Math.max(0, mind.routeIndex); i < Math.min(cells.length, mind.routeIndex + 40); i++) {
                Vector3d at = new Vector3d(grid.x(cells[i]) + 0.5, grid.y(cells[i]) + 0.3, grid.z(cells[i]) + 0.5);
                if (last != null) pen.line(last, at, ROUTE);
                last = at;
            }
        }
        if (mind.searchAt != null && layers.contains("search")) pen.ring(mind.searchAt.x, mind.searchAt.y + 0.3,
                mind.searchAt.z, 0.8, SEARCH);

        if (layers.contains("noise")) {
            long nowMs = System.currentTimeMillis();
            for (NoiseMemory.Heard h : NoiseMemory.recent(ref, cfg.debugNoiseSeconds)) {
                Vector3d n = h.estimatedPosition();
                pen.ring(n.x, n.y + 0.3, n.z, Math.max(0.5, h.uncertainty()), NOISE,
                        1 - (nowMs - h.heardAtMillis()) / (cfg.debugNoiseSeconds * 1000));
            }
            NoiseMemory.Heard taken = NoiseMemory.lastTaken(ref);
            if (taken != null && nowMs - taken.heardAtMillis() < 15000) {
                Vector3d n = taken.estimatedPosition();
                pen.dot(n.x, n.y + 0.3, n.z, NOISE);
            }
        }
        if (layers.contains("suspicion")) {
            double now = Werewolf.seconds();
            Suspicion.Settings s = cfg.suspicion();
            for (Suspicion.Place p : mind.suspicion.places(now, s)) {
                double level = p.level(now, s.halfLife());
                pen.ring(p.at.x, p.at.y + 0.2, p.at.z, s.placeRadius(), SUSPICION, level);
            }
        }
        if (layers.contains("scent")) {
            String world = store.getExternalData().getWorld().getName();
            for (var s : ScentTrails.fresh(world, cfg.debugScentSeconds)) {
                if (s.position().distance(feet) < 24) pen.dot(s.position().x, s.position().y + 0.2, s.position().z,
                        SCENT);
            }
        }
        Director.Hint hint = wolf.director().hint();
        if (hint != null && hint.radius() > 0 && layers.contains("director")) pen.ring(hint.at().x, hint.at().y + 0.3,
                hint.at().z, hint.radius(), HINT);

        if (shapes != null) {
            for (PlayerRef p : players) if (logged.add(p.getUuid())) wolf.log("debug: drew %d shapes for %s",
                    shapes.out.sent, p.getUsername());
        }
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

    private interface Pen {
        void beam(Vector3d eye, ViewCone cone, double range, float yaw, float pitch, Color color, double meter);
        void ball(Vector3d center, double radius, Color color, double meter);
        void flatSector(Vector3d at, float yaw, double widthDegrees, double range, Color color, double meter);
        void gaze(Vector3d eye, double[] dir, double length, Color color);
        void line(Vector3d a, Vector3d b, Color color);
        void ring(double x, double y, double z, double radius, Color color);
        default void ring(double x, double y, double z, double radius, Color color,
                double fade) { ring(x, y, z, radius, color); }
        void dot(double x, double y, double z, Color color);
    }

    private static final class Shapes implements Pen {
        final DebugShapes out;
        private final WerewolfConfig cfg;
        private final float time;
        private final int flags;

        Shapes(DebugShapes out, WerewolfConfig cfg) {
            this.out = out;
            this.cfg = cfg;
            this.time = (float) (cfg.debugEverySeconds + cfg.debugShapeOverlapSeconds);
            this.flags = cfg.debugWireframe ? DebugShapes.FLAG_NONE : DebugShapes.FLAG_NO_WIREFRAME;
        }

        private static Vector3f rgb(Color c) {
            return new Vector3f((c.red & 0xFF) / 255f, (c.green & 0xFF) / 255f, (c.blue & 0xFF) / 255f);
        }

        private float opacity(double meter) {
            return (float) (cfg.debugOpacityMin + (cfg.debugOpacityMax - cfg.debugOpacityMin) * Math.max(0,
                    Math.min(1, meter)));
        }

        @Override
        public void beam(Vector3d eye, ViewCone cone, double range, float yaw, float pitch, Color color, double meter) {
            int n = Math.max(1, cfg.debugBeamLayers);
            float layer = (float) (1 - Math.pow(1 - opacity(meter), 1.0 / n));
            Matrix4d gaze = DebugShapes.gaze(eye, yaw, pitch);
            Vector3f c = rgb(color);
            for (int k = 1; k <= n; k++) {
                double length = range * k / n, s = cone.scale(length);
                double half = cone.horizontal() / 2 * s, up = cone.up() * s, down = cone.down() * s;
                if (half < cfg.debugConeMaxHalfDegrees && (up + down) / 2 < cfg.debugConeMaxHalfDegrees) {
                    out.add(DebugShape.Cone, DebugShapes.viewCone(gaze, half, up, down, length), c, layer, time,
                            flags, null);
                    continue;
                }
                out.addSector(DebugShapes.sectorFrame(gaze, false, 0), length, Math.toRadians(2 * half), 0, c, layer,
                        32, time, flags);
                out.addSector(DebugShapes.sectorFrame(gaze, true, (up - down) / 2), length, Math.toRadians(up + down),
                        0, c, layer, 32, time, flags);
            }
        }

        @Override
        public void ball(Vector3d center, double radius, Color color, double meter) {
            out.addSphere(center, radius, rgb(color), opacity(meter), time, flags);
        }

        @Override
        public void flatSector(Vector3d at, float yaw, double widthDegrees, double range, Color color, double meter) {
            out.addSector(DebugShapes.sectorFrame(DebugShapes.gaze(at, yaw, 0), false, 0), range,
                    Math.toRadians(Math.min(360, widthDegrees)), 0, rgb(color), opacity(meter), 32, time, flags);
        }

        @Override
        public void gaze(Vector3d eye, double[] dir, double length, Color color) {
            out.addArrow(eye, dir[0] * length, dir[1] * length, dir[2] * length, rgb(color),
                    (float) cfg.debugLineOpacity, time, DebugShapes.FLAG_NONE);
        }

        @Override
        public void line(Vector3d a, Vector3d b, Color color) {
            out.addLine(a, b, rgb(color), (float) cfg.debugLineOpacity, cfg.debugLineThickness, time,
                    DebugShapes.FLAG_NONE);
        }

        @Override
        public void ring(double x, double y, double z, double radius, Color color) {
            out.addDisc(new Matrix4d().translate(x, y, z), radius, Math.max(0, radius - cfg.debugRingWidth),
                    rgb(color), (float) cfg.debugAreaOpacity, 48, time, flags);
        }

        @Override
        public void ring(double x, double y, double z, double radius, Color color, double fade) {
            out.addDisc(new Matrix4d().translate(x, y, z), radius, Math.max(0, radius - cfg.debugRingWidth),
                    rgb(color), (float) (cfg.debugAreaOpacity * Math.max(0.1, Math.min(1, fade))), 48, time, flags);
        }

        @Override
        public void dot(double x, double y, double z, Color color) {
            out.addSphere(new Vector3d(x, y, z), 0.15, rgb(color), (float) cfg.debugLineOpacity, time, flags);
        }
    }

    private record Dots(String particle, List<Ref<EntityStore>> eyes, Store<EntityStore> store, int rings,
            double spacing) implements Pen {

        private static Color dim(Color c, double meter) {
            double k = 0.35 + 0.65 * Math.max(0, Math.min(1, meter));
            return new Color((byte) ((c.red & 0xFF) * k), (byte) ((c.green & 0xFF) * k), (byte) ((c.blue & 0xFF) * k));
        }

        @Override
        public void dot(double x, double y, double z, Color color) {
            ParticleUtil.spawnParticleEffect(particle, new Vector3d(x, y, z), 0f, 0f, 0f, 1f, color, eyes, store);
        }

        @Override
        public void line(Vector3d a, Vector3d b, Color color) {
            line(a, b, 0.5, color);
        }

        @Override
        public void gaze(Vector3d eye, double[] g, double length, Color color) {
            line(eye, new Vector3d(eye.x + g[0] * length, eye.y + g[1] * length, eye.z + g[2] * length), spacing,
                    color);
        }

        private void line(Vector3d a, Vector3d b, double step, Color color) {
            int n = Math.max(1, (int) Math.ceil(a.distance(b) / step));
            for (int i = 0; i <= n; i++) {
                double k = (double) i / n;
                dot(a.x + (b.x - a.x) * k, a.y + (b.y - a.y) * k, a.z + (b.z - a.z) * k, color);
            }
        }

        @Override
        public void flatSector(Vector3d at, float yaw, double widthDegrees, double range, Color color, double meter) {
            color = dim(color, meter);
            double x = at.x, y = at.y, z = at.z, half = Math.toRadians(Math.min(360, widthDegrees) / 2);
            int arc = Math.max(2, (int) Math.ceil(range * half * 2 / 1.0));
            for (int i = 0; i <= arc; i++) {
                double a = yaw - half + 2 * half * i / arc;
                dot(x - Math.sin(a) * range, y, z - Math.cos(a) * range, color);
            }
            if (widthDegrees >= 360) return;
            for (double side : new double[]{-half, half}) {
                double a = yaw + side;
                line(at, new Vector3d(x - Math.sin(a) * range, y, z - Math.cos(a) * range), 1.0, color);
            }
        }

        @Override
        public void beam(Vector3d eye, ViewCone cone, double range, float yaw, float pitch, Color color, double meter) {
            color = dim(color, meter);
            for (int k = 1; k <= rings; k++) ellipse(eye, cone, range * k / rings, yaw, pitch, color);
            int steps = Math.max(2, (int) Math.ceil(range / spacing));
            for (int i = 1; i <= steps; i++) {
                double d = range * i / steps, s = cone.scale(d), half = cone.horizontal() / 2 * s;
                for (double[] a : new double[][]{{-half, 0}, {half, 0}, {0, cone.up() * s},
                        {0, -cone.down() * s}}) along(eye, a[0], a[1], d, yaw, pitch, color);
            }
        }

        private void ellipse(Vector3d eye, ViewCone cone, double d, float yaw, float pitch, Color color) {
            double s = cone.scale(d), half = Math.toRadians(cone.horizontal() / 2 * s), up = Math.toRadians(cone.up() * s), down = Math.toRadians(cone.down() * s);
            int n = Math.max(8, (int) Math.ceil(d * Math.PI * (half + (up + down) / 2) / spacing));
            for (int i = 0; i < n; i++) {
                double t = 2 * Math.PI * i / n, sin = Math.sin(t);
                along(eye, Math.toDegrees(half * Math.cos(t)), Math.toDegrees((sin >= 0 ? up : down) * sin), d, yaw,
                        pitch, color);
            }
        }

        private void along(Vector3d eye, double azimuth, double elevation, double d, float yaw, float pitch,
                Color color) {
            double[] v = ViewCone.direction(azimuth, elevation, yaw, pitch);
            dot(eye.x + v[0] * d, eye.y + v[1] * d, eye.z + v[2] * d, color);
        }

        @Override
        public void ball(Vector3d c, double r, Color color, double meter) {
            color = dim(color, meter);
            int n = Math.max(12, (int) Math.ceil(2 * Math.PI * r / spacing));
            for (int i = 0; i < n; i++) {
                double a = 2 * Math.PI * i / n, x = Math.cos(a) * r, y = Math.sin(a) * r;
                dot(c.x + x, c.y, c.z + y, color);
                dot(c.x + x, c.y + y, c.z, color);
                dot(c.x, c.y + y, c.z + x, color);
            }
        }

        @Override
        public void ring(double x, double y, double z, double r, Color color) {
            int n = Math.max(6, (int) Math.ceil(2 * Math.PI * r / 1.0));
            for (int i = 0; i < n; i++) {
                double a = 2 * Math.PI * i / n;
                dot(x + Math.cos(a) * r, y, z + Math.sin(a) * r, color);
            }
        }
    }
}
