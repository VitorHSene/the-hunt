package com.sene.vitor.npcailab.werewolf.debug;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.Color;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.arguments.system.OptionalArg;
import com.hypixel.hytale.server.core.command.system.arguments.system.RequiredArg;
import com.hypixel.hytale.server.core.command.system.arguments.types.ArgTypes;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractCommandCollection;
import com.hypixel.hytale.server.core.command.system.basecommands.CommandBase;
import com.hypixel.hytale.server.core.universe.world.ParticleUtil;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.sene.vitor.npcailab.nav.PathRequest;
import com.sene.vitor.npcailab.nav.RoomGraph;
import com.sene.vitor.npcailab.nav.WalkGrid;
import com.sene.vitor.npcailab.survival.MapLayout;
import com.sene.vitor.npcailab.survival.Survival;
import com.sene.vitor.npcailab.werewolf.Werewolf;
import com.sene.vitor.npcailab.werewolf.WolfNav;
import org.joml.Vector3d;

import java.util.List;

public final class NavCommand extends AbstractCommandCollection {

    private final Werewolf wolf;
    private volatile int[] lastPath;

    public NavCommand(Werewolf wolf) {
        super("nav", "The werewolf's walk grid: /sv nav info, /sv nav path <from> <to>");
        this.wolf = wolf;
        this.tour = new NavTour(wolf);
        setPermissionGroups("OP");
        addSubCommand(new Info());
        addSubCommand(new PathCmd());
        addSubCommand(new Reach());
        addSubCommand(new Rebuild());
        addSubCommand(new Tour());
        Survival.addDebugSource(this::debug);
    }

    private static void reply(CommandContext ctx, String text) {
        ctx.sendMessage(Message.raw(text));
    }

    public static Vector3d place(String text) {
        String[] xyz = text.split("[,/]");
        if (xyz.length == 3) {
            try {
                return new Vector3d(Double.parseDouble(xyz[0]), Double.parseDouble(xyz[1]), Double.parseDouble(xyz[2]));
            } catch (NumberFormatException e) {
                return null;
            }
        }
        String[] p = text.split(":");
        try {
            List<MapLayout.Spot> spots = Survival.layout().spots(MapLayout.Type.valueOf(p[0].toLowerCase()));
            int i = p.length > 1 ? Integer.parseInt(p[1]) : 0;
            if (i < 0 || i >= spots.size()) return null;
            MapLayout.Spot s = spots.get(i);
            return new Vector3d(s.x, s.y, s.z);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private final class Info extends CommandBase {
        Info() { super("info", "Walk grid size, rooms and the body it was built for"); setPermissionGroups("OP"); }

        @Override
        protected void executeSync(CommandContext ctx) {
            WalkGrid g = wolf.nav().grid();
            String text = g == null ? "nav: no walk grid yet" : String.format("nav: %d cells (%d crouch-only), %d "
                    + "rooms, %d regions, %d links; body %s",
                    g.walkableCount(), countCrouch(g), g.rooms().roomCount(), g.rooms().size(), g.rooms().linkCount(), g.body());
            wolf.log("%s", text);
            reply(ctx, text);
        }
    }

    private static int countCrouch(WalkGrid g) {
        int n = 0;
        int[] b = g.blocks().box();
        for (int y = b[1]; y <= b[4]; y++) for (int z = b[2]; z <= b[5]; z++) for (int x = b[0]; x <= b[3]; x++) if (g.crouchOnly(g.cell(x, y, z))) n++;
        return n;
    }

    private final NavTour tour;

    private final class Tour extends CommandBase {
        private final OptionalArg<String> from = withOptionalArg("from",
                "Goal number to start at (default 0), or stop", ArgTypes.STRING);

        Tour() { super("tour", "Walk the wolf through every room it can reach and log where it gets stuck"); setPermissionGroups("OP"); }

        @Override
        protected void executeSync(CommandContext ctx) {
            World w = Survival.world();
            String arg = ctx.provided(from) ? from.get(ctx) : "0";
            if (w == null) {
                reply(ctx, "No survival world.");
                return;
            }
            w.execute(() -> {
                String text;
                if (arg.equalsIgnoreCase("stop")) {
                    tour.stop();
                    text = "tour: stopped";
                } else text = tour.start(w.getEntityStore().getStore(), Integer.parseInt(arg));
                wolf.log("%s", text);
                reply(ctx, text);
            });
        }
    }

    private final class Rebuild extends CommandBase {
        Rebuild() { super("rebuild", "Reload werewolf.properties and rebuild the walk grid from the world (body "
                + "size, costs)"); setPermissionGroups("OP"); }

        @Override
        protected void executeSync(CommandContext ctx) {
            wolf.reload();
            var f = wolf.nav().rebuild();
            if (f == null) reply(ctx, "No map yet.");
            else f.thenAccept(g -> reply(ctx,
                    "Rebuilt: " + g.walkableCount() + " cells, " + g.rooms().roomCount() + " rooms."));
        }
    }

    private final class Reach extends CommandBase {
        private final RequiredArg<String> from = withRequiredArg("from", "den, start, ... or x/y/z", ArgTypes.STRING);

        Reach() { super("reach", "Flood the walk grid from a spot: cells reached and spots within 2.5 blocks of "
                + "them, per type"); setPermissionGroups("OP"); }

        @Override
        protected void executeSync(CommandContext ctx) {
            World w = Survival.world();
            WalkGrid g = wolf.nav().grid();
            Vector3d a = place(from.get(ctx));
            if (w == null || g == null || a == null) {
                reply(ctx, "No walk grid or unknown place.");
                return;
            }
            w.execute(() -> {
                int s = g.nearest(a.x, a.y, a.z, 3);
                int cells = 0;
                int[] box = g.blocks().box();
                for (int y = box[1]; y <= box[4]; y++) for (int z = box[2]; z <= box[5]; z++) for (int x = box[0]; x <= box[3]; x++) {
                    int c = g.cell(x, y, z);
                    if (s >= 0 && g.walkable(c) && g.component(c) == g.component(s)) cells++;
                }
                StringBuilder per = new StringBuilder();
                for (MapLayout.Type t : MapLayout.Type.values()) {
                    List<MapLayout.Spot> spots = Survival.layout().spots(t);
                    if (spots.isEmpty()) continue;
                    long ok = s < 0 ? 0 : spots.stream().filter(sp -> g.approach(sp.x, sp.y, sp.z, 2.5,
                            s) >= 0).count();
                    per.append(' ').append(t).append(' ').append(ok).append('/').append(spots.size());
                    StringBuilder out = new StringBuilder();
                    for (int i = 0; i < spots.size() && s >= 0; i++) {
                        MapLayout.Spot sp = spots.get(i);
                        if (g.approach(sp.x, sp.y, sp.z, 2.5,
                                s) < 0) out.append(out.length() == 0 ? " (out of reach:" : ",").append(' ').append(t).append(':').append(i);
                    }
                    if (out.length() > 0) per.append(out).append(')');
                }
                String text = String.format("nav: reach from %s: %d of %d wolf cells;%s", from.get(ctx), cells,
                        g.walkableCount(), per);
                wolf.log("%s", text);
                reply(ctx, text);
            });
        }
    }

    private final class PathCmd extends CommandBase {
        private final RequiredArg<String> from = withRequiredArg("from",
                "den, start, door, hide:3, key:0 ... or x/y/z", ArgTypes.STRING);
        private final RequiredArg<String> to = withRequiredArg("to", "den, start, door, hide:3, key:0 ... or x/y/z",
                ArgTypes.STRING);

        PathCmd() { super("path", "Plan the wolf's path between two spots and print its length and the rooms it "
                + "crosses"); setPermissionGroups("OP"); }

        @Override
        protected void executeSync(CommandContext ctx) {
            World w = Survival.world();
            WalkGrid g = wolf.nav().grid();
            Vector3d a = place(from.get(ctx)), b = place(to.get(ctx));
            if (w == null || g == null || a == null || b == null) {
                reply(ctx, g == null ? "No walk grid yet." : "Unknown place; use a spot like den, start, hide:3 or x/y/z.");
                return;
            }
            String fromName = from.get(ctx), toName = to.get(ctx);
            w.execute(() -> {
                try {
                    reply(ctx, plan(g, fromName, a, toName, b));
                } catch (RuntimeException e) {
                    wolf.warn("nav: path %s -> %s failed: %s", fromName, toName, e);
                }
            });
        }
    }

    private String plan(WalkGrid g, String fromName, Vector3d a, String toName, Vector3d b) {
        int s = g.nearest(a.x, a.y, a.z, 3), t = g.nearest(b.x, b.y, b.z, 3);
        if (s < 0 || t < 0) {
            String text = String.format("nav: path %s -> %s: %s has no wolf cell within 3 blocks", fromName, toName,
                    s < 0 ? fromName : toName);
            wolf.log("%s", text);
            return text;
        }
        long t0 = System.nanoTime();
        PathRequest r = new PathRequest(g, s, t, wolf.config().pathMaxExpansions);
        int slices = 0;
        while (r.step(wolf.config().pathBudgetPerTick) == PathRequest.Status.RUNNING) slices++;
        double ms = (System.nanoTime() - t0) / 1e6;
        String text;
        if (r.status() != PathRequest.Status.FOUND) {
            text = String.format("nav: path %s -> %s: NO PATH (room route %s, %d nodes expanded, %.1f ms)", fromName,
                    toName,
                    r.roomRoute() == null ? "none" : r.roomRoute().size() + " regions", r.expanded(), ms);
        } else {
            PathRequest.Path p = r.path();
            lastPath = p.cells();
            StringBuilder rooms = new StringBuilder();
            for (int id : p.regions()) {
                RoomGraph.Region reg = g.rooms().region(id);
                if (!reg.doorway()) rooms.append(rooms.isEmpty() ? "" : " > ").append(id).append('(').append(WolfNav.bandName(reg.band())).append(')');
            }
            long rooms2 = p.regions().stream().filter(id -> !g.rooms().region(id).doorway()).count();
            text = String.format("nav: path %s -> %s: %d cells, cost %.1f, %d rooms crossed [%s], %d nodes in %d slices of %d, %.1f ms, %s",
                    fromName, toName, p.cells().length, p.cost(), rooms2, rooms, r.expanded(), slices + 1, wolf.config().pathBudgetPerTick, ms,
                    p.usedFallback() ? "plain A* fallback" : "room route then corridor A*");
        }
        wolf.log("%s", text);
        return text;
    }

    private String debug(Store<EntityStore> store, Ref<EntityStore> viewer, Vector3d pos) {
        WalkGrid g = wolf.nav().grid();
        if (g == null) return "Nav: no walk grid";
        int c = g.nearest(pos.x, pos.y, pos.z, 2);
        int bx = (int) Math.floor(pos.x), by = (int) Math.floor(pos.y + 0.05), bz = (int) Math.floor(pos.z);
        String here;
        if (c < 0) here = g.playerOnly(bx, by, bz) ? "player-only (the wolf cannot get here)" : "no wolf cell near";
        else {
            RoomGraph.Region r = g.rooms().region(g.rooms().regionOf(c));
            here = String.format("%s %d (%d cells)%s", r.doorway() ? "doorway" : "room", r.id(), r.cells(),
                    g.crouchOnly(c) ? ", wolf crouches here" : "");
        }
        int[] path = lastPath;
        if (path != null) {
            List<Ref<EntityStore>> one = List.of(viewer);
            Color tint = new Color((byte) 255, (byte) 60, (byte) 40);
            double range = wolf.config().debugPathRange;
            for (int i = 0; i < path.length; i += 2) {
                double[] p = g.center(path[i]);
                if (Math.abs(p[0] - pos.x) + Math.abs(p[2] - pos.z) > range || Math.abs(p[1] - pos.y) > 8) continue;
                ParticleUtil.spawnParticleEffect(wolf.config().debugParticle, new Vector3d(p[0], p[1] + 0.3, p[2]),
                        0f, 0f, 0f, 1f, tint, one, store);
            }
        }
        return "Nav: " + here + (path == null ? "" : "; last /sv nav path in red");
    }
}
