package com.sene.vitor.npcailab.werewolf;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.arguments.system.OptionalArg;
import com.hypixel.hytale.server.core.command.system.arguments.system.RequiredArg;
import com.hypixel.hytale.server.core.command.system.arguments.types.ArgTypes;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractCommandCollection;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractPlayerCommand;
import com.hypixel.hytale.server.core.command.system.basecommands.CommandBase;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.sene.vitor.npcailab.survival.Survival;
import com.sene.vitor.npcailab.survival.SurvivalEvents;
import com.sene.vitor.npcailab.werewolf.director.Director;
import org.joml.Vector3d;

import java.util.function.Consumer;

final class WolfCommand extends AbstractCommandCollection {

    private final Werewolf wolf;

    WolfCommand(Werewolf wolf) {
        super("wolf", "The werewolf: spawn, despawn, noise, goto, target, state, reload");
        this.wolf = wolf;
        setPermissionGroups("OP");
        addSubCommand(new Spawn());
        addSubCommand(new Simple("despawn", "Remove the werewolf", store -> wolf.despawn(store)));
        addSubCommand(new Debug());
        addSubCommand(new Noise());
        addSubCommand(new PlaceCmd("goto", "The director orders the wolf to search at a place (as a front-stage hint)", at -> {
            Director.Hint h = wolf.director().order(at);
            wolf.log("director: order %d, search at %.0f %.0f %.0f", h.id(), at.x, at.y, at.z);
        }));
        addSubCommand(new PlaceCmd("target", "Where the director thinks the player is while no match runs", at -> {
            wolf.setFakePlayer(at);
            wolf.log("director: fake player at %.0f %.0f %.0f", at.x, at.y, at.z);
        }));
        addSubCommand(new Simple("state", "State, sight meters, route, memory, menace", store -> {}));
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
                d.hint() == null ? "-" : String.format("%d at %.0f %.0f %.0f", d.hint().id(), d.hint().at().x, d.hint().at().y, d.hint().at().z));
        if (ref == null) return "wolf: none; " + director;
        WolfMind m = WolfMind.of(ref);
        Vector3d at = Werewolf.position(store, ref);
        return String.format("wolf: %s at %.1f %.1f %.1f; sight focused %.2f main %.2f peripheral %.2f (in %s, light %d%s); hidden %.2f%s; "
                        + "route %s (%s); searched %d rooms %d spots, next %s; %s; last: %s",
                Werewolf.stateOf(store, ref), at == null ? 0 : at.x, at == null ? 0 : at.y, at == null ? 0 : at.z,
                m.focused, m.main, m.peripheral, m.inCone.isEmpty() ? "no cone" : m.inCone, m.light, m.torch ? ", torch" : "",
                m.hiddenMeter, m.foundHidden ? " FOUND" : "",
                m.routeCells == null ? "-" : m.routeIndex + "/" + m.routeCells.length, m.routeNote,
                m.searchedRooms.size(), m.searchedSpots.size(), m.searchKind.isEmpty() ? "-" : m.searchKind + " " + m.searchId,
                director, m.note);
    }

    private final class Debug extends AbstractPlayerCommand {
        Debug() { super("debug", "Toggle live particles of the wolf's sight cones, sight ray, route, search spot, heard noise, scent and director area"); setPermissionGroups("OP"); }

        @Override
        protected void execute(CommandContext ctx, Store<EntityStore> store, Ref<EntityStore> ref, PlayerRef player, World world) {
            boolean on = wolf.debugDraw.toggle(player.getUuid());
            ctx.sendMessage(Message.raw(on ? "Wolf debug on: red/orange/yellow cones (brighter = meter filling), green/grey sight ray, cyan route, magenta search spot, blue heard noise, green scent, purple director area."
                    : "Wolf debug off."));
            wolf.log("debug drawing %s for %s", on ? "on" : "off", player.getUsername());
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
        private final OptionalArg<String> where = withOptionalArg("place", "den (default), start, hide:3 ... or x/y/z", ArgTypes.STRING);

        Spawn() { super("spawn", "Spawn the werewolf role (default at the den)"); setPermissionGroups("OP"); }

        @Override
        protected void executeSync(CommandContext ctx) {
            Vector3d at = NavCommand.place(ctx.provided(where) ? where.get(ctx) : "den");
            if (at == null) {
                reply(ctx, "Unknown place.");
                return;
            }
            onWorld(ctx, store -> wolf.spawn(store, at, 0f));
        }
    }

    private final class PlaceCmd extends CommandBase {
        private final RequiredArg<String> where = withRequiredArg("place", "den, start, hide:3 ... x/y/z, or wolf (where the wolf stands)", ArgTypes.STRING);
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

    private final class Noise extends CommandBase {
        private final RequiredArg<String> where = withRequiredArg("place", "den, start, hide:3 ... or x/y/z", ArgTypes.STRING);
        private final RequiredArg<Double> loudness = withRequiredArg("loudness", "How far it carries, in blocks", ArgTypes.DOUBLE);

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
