package com.sene.vitor.npcailab.werewolf.debug;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.math.shape.Box;
import com.hypixel.hytale.math.util.MathUtil;
import com.hypixel.hytale.protocol.BlockMaterial;
import com.hypixel.hytale.server.core.HytaleServer;
import com.hypixel.hytale.server.core.asset.type.blockhitbox.BlockBoundingBoxes;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.modules.collision.CollisionModuleConfig;
import com.hypixel.hytale.server.core.modules.collision.WorldUtil;
import com.hypixel.hytale.server.core.modules.entity.component.BoundingBox;
import com.hypixel.hytale.server.core.modules.entity.component.ModelComponent;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.npc.components.NPCComponent;
import com.hypixel.hytale.server.npc.movement.controllers.MotionController;
import com.hypixel.hytale.server.npc.movement.controllers.MotionControllerBase;
import com.hypixel.hytale.server.npc.movement.controllers.ProbeMoveData;
import com.sene.vitor.npcailab.survival.Survival;
import com.sene.vitor.npcailab.werewolf.Werewolf;
import com.sene.vitor.npcailab.werewolf.WolfMind;
import org.joml.Vector3d;

import java.util.EnumSet;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

public final class WolfProbe {

    private final Werewolf wolf;
    private ScheduledFuture<?> clock;
    private Vector3d at;
    private double radius;
    private String last = "";

    public WolfProbe(Werewolf wolf) {
        this.wolf = wolf;
    }

    public String start(Store<EntityStore> store, Vector3d at, double radius) {
        stop();
        this.at = at;
        this.radius = radius;
        Ref<EntityStore> ref = wolf.wolf();
        if (ref == null) return "probe: no wolf";
        wolf.log("probe: %s", body(store, ref));
        World w = store.getExternalData().getWorld();
        int bx = (int) Math.floor(at.x), by = (int) Math.floor(at.y), bz = (int) Math.floor(at.z);
        for (int y = by - 1; y <= by + 3; y++) {
            StringBuilder row = new StringBuilder();
            for (int z = bz - 1; z <= bz + 1; z++) for (int x = bx - 1; x <= bx + 1; x++) {
                String b = hitbox(w, x, y, z);
                if (b != null) row.append(String.format(" [%d %d %d %s]", x, y, z, b));
            }
            wolf.log("probe: blocks y=%d:%s", y, row.length() == 0 ? " none" : row);
        }
        probeMoves(store, ref, bx + 0.5, by, bz + 0.5);
        clock = HytaleServer.get().getTaskScheduler().scheduleAtFixedRate(() -> {
            World sw = Survival.world();
            if (sw != null) sw.execute(this::tick);
        }, 30, 30, TimeUnit.MILLISECONDS);
        return String.format("probe: on at %.1f %.1f %.1f, radius %.1f", at.x, at.y, at.z, radius);
    }

    private void probeMoves(Store<EntityStore> store, Ref<EntityStore> ref, double x, double y, double z) {
        NPCComponent npc = store.getComponent(ref, NPCComponent.getComponentType());
        MotionController mc = npc == null || npc.getRole() == null ? null : npc.getRole().getActiveMotionController();
        if (mc == null) return;
        double[][] dirs = {{0, -1}, {0, 1}, {-1, 0}, {1, 0}};
        for (double[] from : new double[][]{{0, 0}, {0, 1}, {0, -1}}) for (double[] d : dirs) {
            ProbeMoveData pm = new ProbeMoveData();
            pm.setRelaxedConstraints(EnumSet.copyOf(mc.getRelaxedConstraints()));
            pm.setSaveSegments(true);
            Vector3d start = new Vector3d(x + from[0], y, z + from[1]), end = new Vector3d(start.x + d[0], y,
                    start.z + d[1]);
            pm.setPosition(start).setDirection(new Vector3d(d[0], 0, d[1]));
            double dist = mc.probeMove(ref, pm, store);
            ProbeMoveData.Segment last = pm.segments[pm.segmentCount - 1];
            wolf.log("probe: engine probeMove %.1f %.1f %.1f -> %.1f %.1f: %.2f of 1.00, ends %s block %d; breathing at the end: %s",
                    start.x, start.y, start.z, end.x, end.z, dist, last.type, last.blockId, breathing(store, ref, end));
        }
    }

    private static String breathing(Store<EntityStore> store, Ref<EntityStore> ref, Vector3d feet) {
        NPCComponent npc = store.getComponent(ref, NPCComponent.getComponentType());
        World w = store.getExternalData().getWorld();
        double y = feet.y + ModelComponent.getEyeHeight(ref, store) + CollisionModuleConfig.MOVEMENT_THRESHOLD;
        long packed = WorldUtil.getPackedMaterialAndFluidAtPosition(w.getChunkStore(), feet.x, y, feet.z);
        BlockMaterial material = BlockMaterial.VALUES[MathUtil.unpackLeft(packed)];
        boolean ok = npc != null && npc.getRole().couldBreathe(material, MathUtil.unpackRight(packed));
        return String.format("y %.2f %s %s -> %s", y,
                name(w, (int) Math.floor(feet.x), (int) Math.floor(y),
                (int) Math.floor(feet.z)), material, ok ? "valid" : "INVALID");
    }

    public void stop() {
        if (clock != null) clock.cancel(false);
        clock = null;
    }

    static String body(Store<EntityStore> store, Ref<EntityStore> ref) {
        NPCComponent npc = store.getComponent(ref, NPCComponent.getComponentType());
        MotionController mc = npc == null || npc.getRole() == null ? null : npc.getRole().getActiveMotionController();
        ModelComponent mod = store.getComponent(ref, ModelComponent.getComponentType());
        BoundingBox bb = store.getComponent(ref, BoundingBox.getComponentType());
        float eye = ModelComponent.getEyeHeight(ref, store);
        return String.format("motion %s collision box %s (height %.3f), climb %.2f; BoundingBox component %s; model "
                + "%s scale %.2f box %s crouch box %s eye %.2f; breathing sample at feet + %.5f",
                mc == null ? "-" : mc.getType(), mc == null ? "-" : fmt(mc.getCollisionBoundingBox()),
                mc == null ? 0 : mc.getCollisionBoundingBox().max.y - mc.getCollisionBoundingBox().min.y, mc == null ? 0 : mc.getMaxClimbHeight(),
                bb == null ? "-" : fmt(bb.getBoundingBox()),
                mod == null ? "-" : mod.getModel().getModelAssetId(), mod == null ? 0 : mod.getModel().getScale(),
                mod == null ? "-" : fmt(mod.getModel().getBoundingBox()), mod == null ? "-" : fmt(mod.getModel().getCrouchBoundingBox()),
                eye, eye + CollisionModuleConfig.MOVEMENT_THRESHOLD);
    }

    private void tick() {
        World w = Survival.world();
        Ref<EntityStore> ref = wolf.wolf();
        if (clock == null || w == null || ref == null || !ref.isValid()) return;
        Store<EntityStore> store = w.getEntityStore().getStore();
        Vector3d p = Werewolf.position(store, ref);
        if (p == null || p.distance(at) > radius) return;
        NPCComponent npc = store.getComponent(ref, NPCComponent.getComponentType());
        MotionController mc = npc == null || npc.getRole() == null ? null : npc.getRole().getActiveMotionController();
        if (mc == null) return;
        Box box = mc.getCollisionBoundingBox();
        String kind = mc instanceof MotionControllerBase b ? b.getMotionKind().toString() : "?";
        WolfMind m = WolfMind.of(ref);
        String line = String.format("pos %.2f %.2f %.2f kind %s nav %s obstructed %s onGround %s top %.2f breathing %s; %s waypoint %s",
                p.x, p.y, p.z, kind, mc.getNavState(), mc.isObstructed(), mc.onGround(), p.y + box.max.y, breathing(store, ref, p), Werewolf.stateOf(store, ref),
                m.waypoint == null ? "-" : String.format("%.1f %.1f %.1f", m.waypoint.x, m.waypoint.y, m.waypoint.z));
        if (line.equals(last)) return;
        last = line;
        wolf.log("probe: %s", line);
    }

    private static String fmt(Box b) {
        return b == null ? "-" : String.format("(%.2f %.2f %.2f)..(%.2f %.2f %.2f)", b.min.x, b.min.y, b.min.z,
                b.max.x, b.max.y, b.max.z);
    }

    private static BlockSection section(World w, int x, int y, int z) {
        Ref<ChunkStore> s = w.getChunkStore().getChunkSectionReferenceAtBlock(x, y, z);
        return s == null || !s.isValid() ? null : w.getChunkStore().getStore().getComponent(s,
                BlockSection.getComponentType());
    }

    private static String name(World w, int x, int y, int z) {
        BlockSection s = section(w, x, y, z);
        BlockType t = s == null ? null : BlockType.getAssetMap().getAsset(s.get(x, y, z));
        return t == null ? "?" : t.getId() + " " + t.getMaterial();
    }

    private static String hitbox(World w, int x, int y, int z) {
        BlockSection s = section(w, x, y, z);
        if (s == null) return "?";
        BlockType t = BlockType.getAssetMap().getAsset(s.get(x, y, z));
        if (t == null || t.getId().equals("Empty")) return null;
        int filler = s.getFiller(x, y, z);
        BlockBoundingBoxes hb = BlockBoundingBoxes.getAssetMap().getAsset(t.getHitboxTypeIndex());
        Box b = hb == null ? null : hb.get(s.getRotationIndex(x, y, z)).getBoundingBox();
        return String.format("%s%s %s hitbox %s y %.2f..%.2f", t.getId(), filler != 0 ? "(filler)" : "",
                t.getMaterial(), t.getHitboxType(),
                b == null ? 0 : y + b.min.y, b == null ? 0 : y + b.max.y);
    }
}
