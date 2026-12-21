package com.sene.vitor.npcailab.werewolf;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.HytaleServer;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.arguments.system.OptionalArg;
import com.hypixel.hytale.server.core.command.system.arguments.system.RequiredArg;
import com.hypixel.hytale.server.core.command.system.arguments.types.ArgTypes;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractCommandCollection;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractPlayerCommand;
import com.hypixel.hytale.server.core.command.system.basecommands.CommandBase;
import com.hypixel.hytale.server.core.modules.entity.component.HeadRotation;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.npc.role.RoleDebugFlags;
import com.hypixel.hytale.server.npc.role.support.DebugSupport;
import com.sene.vitor.npcailab.Perf;
import com.sene.vitor.npcailab.survival.Survival;
import com.sene.vitor.npcailab.survival.SurvivalEvents;
import com.sene.vitor.npcailab.werewolf.debug.NavCommand;
import com.sene.vitor.npcailab.werewolf.debug.WolfProbe;
import com.sene.vitor.npcailab.werewolf.director.Director;
import org.joml.Vector3d;

import java.util.EnumSet;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

final class WolfCommand extends AbstractCommandCollection {

    private final Werewolf wolf;
    private final WolfProbe probe;

    WolfCommand(Werewolf wolf) {
        super("wolf", "The werewolf: spawn, despawn, noise, goto, target, state, reload");
        this.wolf = wolf;
        this.probe = new WolfProbe(wolf);
        setPermissionGroups("OP");
        addSubCommand(new Spawn());
        addSubCommand(new Simple("despawn", "Remove the werewolf and any test prey", store -> {
            wolf.despawn(store);
            wolf.despawnPrey(store);
        }));
        addSubCommand(new Prey());
        addSubCommand(new Trace());
        addSubCommand(new Probe());
        addSubCommand(new Debug());
        addSubCommand(new Jumpscare());
        addSubCommand(new Noise());
        addSubCommand(new PerfCmd());
        addSubCommand(new PlaceCmd("goto",
                "The director orders the wolf to search at a place (as a front-stage hint)", at -> {
            Director.Hint h = wolf.director().order(at);
            wolf.log("director: order %d, search at %.0f %.0f %.0f", h.id(), at.x, at.y, at.z);
        }));
        addSubCommand(new PlaceCmd("target", "Where the director thinks the player is while no match runs", at -> {
            wolf.setFakePlayer(at);
            wolf.log("director: fake player at %.0f %.0f %.0f", at.x, at.y, at.z);
        }));
        addSubCommand(new Simple("state", "State, sight meters, route, memory, menace", store -> {}));
        addSubCommand(new Menace());
        addSubCommand(new Simple("reload", "Reload werewolf.properties", store -> wolf.log("%s", wolf.reload())));
    }

    private static void reply(CommandContext ctx, String text) {
        ctx.sendMessage(Message.raw(text));
    }

    private void onWorld(CommandContext ctx, Consumer<Store<EntityStore>> action) {
        World w = Survival.world();
        if (w == null) {
            reply(ctx, "No survival world.");
            return;
        }
        w.execute(() -> {
            try {
                Store<EntityStore> store = w.getEntityStore().getStore();
                action.accept(store);
                String s = state(store);
                wolf.log("%s", s);
                reply(ctx, s);
            } catch (RuntimeException e) {
                wolf.warn("/sv wolf failed: %s", e);
            }
        });
    }

    private String state(Store<EntityStore> store) {
        Ref<EntityStore> ref = wolf.wolf();
        Director d = wolf.director();
        String director = String.format("director: menace %.0f, %s stage, hint %s", d.menace(), d.stage(),
                d.hint() == null ? "-" : String.format("%d at %.0f %.0f %.0f", d.hint().id(), d.hint().at().x,
                        d.hint().at().y, d.hint().at().z));
        if (ref == null) return "wolf: none; " + director;
        WolfMind m = WolfMind.of(ref);
        Vector3d at = Werewolf.position(store, ref);
        StringBuilder eyes = new StringBuilder();
        for (WolfEyes.Eye e : WolfEyes.of(store, ref)) {
            var c = e.cone() == null ? null : e.cone().cone();
            eyes.append(c == null ? String.format(" %s %.0fb/%.0fdeg", e.tag(), e.range(), e.sectorDegrees())
                    : String.format(" %s %.1fb/%.0fx%.0f+%.0f narrow %.1f", e.tag(), e.range(), c.horizontal(),
                    c.up(), c.down(), c.narrow()));
        }
        return String.format("wolf: %s at %.1f %.1f %.1f, %s; target %s; eyes%s; meters%s; hidden %.2f%s; "
                        + "route %s (%s); searched %d rooms %d spots, next %s; %s; last: %s",
                Werewolf.stateOf(store, ref), at == null ? 0 : at.x, at == null ? 0 : at.y, at == null ? 0 : at.z, WolfReport.facing(store, ref), WolfReport.target(store, ref, at), eyes, m.meters(),
                m.hiddenMeter, m.foundHidden ? " FOUND" : "",
                m.routeCells == null ? "-" : m.routeIndex + "/" + m.routeCells.length, m.routeNote,
                m.searchedRooms.size(), m.searchedSpots.size(), m.searchKind.isEmpty() ? "-" : m.searchKind + " " + m.searchId,
                director, m.note);
    }

    private static final double DEFAULT_PERF_SECONDS = 30;

    private static final EnumSet<RoleDebugFlags> VIS = EnumSet.of(
            RoleDebugFlags.VisSensorRanges, RoleDebugFlags.VisMarkedTargets,
            RoleDebugFlags.VisPath);

    private final class Debug extends AbstractPlayerCommand {
        Debug() { super("debug", "Toggle live debug shapes of the wolf's sight cones, sight ray, route, search "
                + "spot, heard noise, scent and director area"); setPermissionGroups("OP"); }

        @Override
        protected void execute(CommandContext ctx, Store<EntityStore> store, Ref<EntityStore> ref, PlayerRef player,
                World world) {
            boolean on = wolf.debugDraw.toggle(player);
            Ref<EntityStore> w = wolf.wolf();
            var debug = w == null ? null : store.getComponent(w, DebugSupport.getComponentType());
            if (debug != null) {
                var flags = EnumSet.copyOf(debug.getDebugFlags());
                if (on && wolf.config().debugEngineFlags) flags.addAll(VIS); else flags.removeAll(VIS);
                debug.setDebugFlags(flags);
            }
            ctx.sendMessage(Message.raw(on ? "Wolf debug on: red/orange/yellow 3D cones and pink close sphere "
                    + "(brighter = meter filling), white gaze, green/grey sight ray, cyan route, magenta search "
                    + "spot, blue heard noise, green scent, purple director area."
                    : "Wolf debug off."));
            wolf.log("debug drawing %s for %s", on ? "on" : "off", player.getUsername());
        }
    }

    private final class Jumpscare extends AbstractPlayerCommand {
        Jumpscare() { super("jumpscare",
                "Play the catch jumpscare on yourself with the current wolf (no catch)"); setPermissionGroups("OP"); }

        @Override
        protected void execute(CommandContext ctx, Store<EntityStore> store, Ref<EntityStore> ref, PlayerRef player,
                World world) {
            Ref<EntityStore> w = wolf.wolf();
            if (w == null || w.getStore() != store) {
                ctx.sendMessage(Message.raw("No wolf in your world: /sv wolf spawn first."));
                return;
            }
            WolfJumpscare.play(wolf, store, w, ref, () -> {});
        }
    }

    private final class Simple extends CommandBase {
        private final Consumer<Store<EntityStore>> action;

        Simple(String name, String description, Consumer<Store<EntityStore>> action) {
            super(name, description);
            setPermissionGroups("OP");
            this.action = action;
        }

        @Override
        protected void executeSync(CommandContext ctx) {
            onWorld(ctx, action);
        }
    }

    private final class Spawn extends CommandBase {
        private final OptionalArg<String> where = withOptionalArg("place",
                "den (default), start, hide:3 ... or x/y/z", ArgTypes.STRING);
        private final OptionalArg<String> role = withOptionalArg("role",
                "Role to spawn instead of werewolf.properties role (e.g. Werewolf_Zero_Test)", ArgTypes.STRING);
        private final OptionalArg<Double> yaw = withOptionalArg("yaw", "Facing, degrees (0 looks toward -z)",
                ArgTypes.DOUBLE);

        Spawn() { super("spawn", "Spawn the werewolf role (default at the den)"); setPermissionGroups("OP"); }

        @Override
        protected void executeSync(CommandContext ctx) {
            Vector3d at = NavCommand.place(ctx.provided(where) ? where.get(ctx) : "den");
            if (at == null) {
                reply(ctx, "Unknown place.");
                return;
            }
            String r = ctx.provided(role) ? role.get(ctx) : wolf.config().role;
            float y = ctx.provided(yaw) ? (float) Math.toRadians(yaw.get(ctx)) : 0f;
            onWorld(ctx, store -> wolf.spawn(store, at, y, r));
        }
    }

    private final class Prey extends CommandBase {
        private final RequiredArg<String> where = withRequiredArg("place",
                "ahead, behind, clear, or a place (den, hide:3, x/y/z)", ArgTypes.STRING);
        private final OptionalArg<Double> distance = withOptionalArg("distance",
                "Blocks, for ahead/behind (default 8)", ArgTypes.DOUBLE);
        private final OptionalArg<Double> angle = withOptionalArg("angle",
                "Degrees off where the wolf looks, for ahead (+ = to its left)", ArgTypes.DOUBLE);
        private final OptionalArg<Double> up = withOptionalArg("up", "Blocks above the wolf's feet", ArgTypes.DOUBLE);
        private final OptionalArg<String> role = withOptionalArg("role",
                "Prey role (default werewolf.properties preyRole; Werewolf_Test_Prey_Runner flees)", ArgTypes.STRING);

        Prey() { super("prey", "Spawn a test prey NPC (Werewolf_Zero_Test sees it as a player)"); setPermissionGroups("OP"); }

        @Override
        protected void executeSync(CommandContext ctx) {
            String text = where.get(ctx);
            if (text.equalsIgnoreCase("clear")) {
                onWorld(ctx, wolf::despawnPrey);
                return;
            }
            double d = ctx.provided(distance) ? distance.get(ctx) : 8;
            boolean ahead = text.equalsIgnoreCase("ahead"), behind = text.equalsIgnoreCase("behind");
            Vector3d fixed = ahead || behind ? null : NavCommand.place(text);
            if (!ahead && !behind && fixed == null) {
                reply(ctx, "Unknown place.");
                return;
            }
            onWorld(ctx, store -> {
                Vector3d at = fixed;
                if (at == null) {
                    Ref<EntityStore> ref = wolf.wolf();
                    Vector3d w = ref == null ? null : Werewolf.position(store, ref);
                    var head = ref == null ? null : store.getComponent(ref, HeadRotation.getComponentType());
                    if (w == null || head == null) {
                        wolf.log("prey: no wolf to place it from");
                        return;
                    }
                    double yaw = head.getRotation().yaw() + Math.toRadians(ctx.provided(angle) ? angle.get(ctx) : 0), k = behind ? -d : d;
                    at = new Vector3d(w.x - Math.sin(yaw) * k, w.y + (ctx.provided(up) ? up.get(ctx) : 0),
                            w.z - Math.cos(yaw) * k);
                }
                wolf.spawnPrey(store, at, ctx.provided(role) ? role.get(ctx) : wolf.config().preyRole);
            });
        }
    }

    private final class Trace extends CommandBase {
        private final RequiredArg<String> flags = withRequiredArg("flags",
                "Comma-separated RoleDebugFlags or presets, or off", ArgTypes.STRING);

        Trace() { super("trace", "Set the engine debug flags on the wolf (log goes to the server log)"); setPermissionGroups("OP"); }

        @Override
        protected void executeSync(CommandContext ctx) {
            String text = flags.get(ctx);
            onWorld(ctx, store -> {
                Ref<EntityStore> ref = wolf.wolf();
                var debug = ref == null ? null : store.getComponent(ref, DebugSupport.getComponentType());
                if (debug == null) {
                    wolf.log("trace: no wolf");
                    return;
                }
                var set = text.equalsIgnoreCase("off") ? EnumSet.noneOf(RoleDebugFlags.class)
                        : RoleDebugFlags.getFlags(text.split("[,+]"));
                debug.setDebugFlags(set);
                wolf.log("trace: engine debug flags %s", set);
            });
        }
    }

    private final class Probe extends CommandBase {
        private final RequiredArg<String> where = withRequiredArg("place", "x/y/z, a spot, or off", ArgTypes.STRING);
        private final OptionalArg<Double> radius = withOptionalArg("radius", "Blocks (default 3)", ArgTypes.DOUBLE);

        Probe() { super("probe", "Log the wolf's collision box, the block hitboxes at a place and its moves near it"); setPermissionGroups("OP"); }

        @Override
        protected void executeSync(CommandContext ctx) {
            String text = where.get(ctx);
            if (text.equalsIgnoreCase("off")) {
                probe.stop();
                reply(ctx, "probe: off");
                return;
            }
            Vector3d at = NavCommand.place(text);
            if (at == null) {
                reply(ctx, "Unknown place.");
                return;
            }
            double r = ctx.provided(radius) ? radius.get(ctx) : 3;
            onWorld(ctx, store -> wolf.log("%s", probe.start(store, at, r)));
        }
    }

    private final class PlaceCmd extends CommandBase {
        private final RequiredArg<String> where = withRequiredArg("place",
                "den, start, hide:3 ... x/y/z, or wolf (where the wolf stands)", ArgTypes.STRING);
        private final Consumer<Vector3d> action;

        PlaceCmd(String name, String description, Consumer<Vector3d> action) {
            super(name, description);
            setPermissionGroups("OP");
            this.action = action;
        }

        @Override
        protected void executeSync(CommandContext ctx) {
            String text = where.get(ctx);
            if (text.equalsIgnoreCase("wolf")) {
                onWorld(ctx, store -> {
                    Ref<EntityStore> ref = wolf.wolf();
                    Vector3d at = ref == null ? null : Werewolf.position(store, ref);
                    if (at != null) action.accept(at);
                });
                return;
            }
            Vector3d at = NavCommand.place(text);
            if (at == null) reply(ctx, "Unknown place.");
            else onWorld(ctx, store -> action.accept(at));
        }
    }

    private final class Menace extends CommandBase {
        private final RequiredArg<Double> value = withRequiredArg("value", "0..100", ArgTypes.DOUBLE);

        Menace() { super("menace", "Set the director's menace gauge"); setPermissionGroups("OP"); }

        @Override
        protected void executeSync(CommandContext ctx) {
            double v = value.get(ctx);
            onWorld(ctx, store -> {
                wolf.director().setMenace(v);
                wolf.log("director: menace set to %.0f", v);
            });
        }
    }

    private final class PerfCmd extends CommandBase {
        private final OptionalArg<Double> seconds = withOptionalArg("seconds", "How long to sample (default 30)",
                ArgTypes.DOUBLE);

        PerfCmd() { super("perf", "Time what the wolf costs per server tick, then log the result"); setPermissionGroups("OP"); }

        @Override
        protected void executeSync(CommandContext ctx) {
            double s = seconds.get(ctx) == null ? DEFAULT_PERF_SECONDS : seconds.get(ctx);
            Perf.begin();
            reply(ctx, String.format("Sampling the wolf for %.0f s.", s));
            HytaleServer.get().getTaskScheduler().schedule(() -> wolf.log("%s", Perf.finish()),
                    (long) (s * 1000), TimeUnit.MILLISECONDS);
        }
    }

    private final class Noise extends CommandBase {
        private final RequiredArg<String> where = withRequiredArg("place", "den, start, hide:3 ... or x/y/z",
                ArgTypes.STRING);
        private final RequiredArg<Double> loudness = withRequiredArg("loudness", "How far it carries, in blocks",
                ArgTypes.DOUBLE);

        Noise() { super("noise", "A thrown-rubble noise at a place, as if the player made it"); setPermissionGroups("OP"); }

        @Override
        protected void executeSync(CommandContext ctx) {
            Vector3d at = NavCommand.place(where.get(ctx));
            if (at == null) {
                reply(ctx, "Unknown place.");
                return;
            }
            double l = loudness.get(ctx);
            onWorld(ctx, store -> {
                wolf.log("test noise THROW at %.0f %.0f %.0f, carries %.0f blocks", at.x, at.y, at.z, l);
                Survival.noise(at, l, SurvivalEvents.NoiseSource.THROW);
            });
        }
    }
}
