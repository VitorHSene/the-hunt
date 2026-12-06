package com.sene.vitor.npcailab.commands;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.arguments.system.OptionalArg;
import com.hypixel.hytale.server.core.command.system.arguments.system.RequiredArg;
import com.hypixel.hytale.server.core.command.system.arguments.types.ArgTypes;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractCommandCollection;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractPlayerCommand;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.sene.vitor.npcailab.survival.MapLayout;
import com.sene.vitor.npcailab.survival.Survival;
import com.sene.vitor.npcailab.survival.SurvivalRun;
import org.joml.Vector3d;

public class SurvivalCommand extends AbstractCommandCollection {

    public SurvivalCommand(Survival survival) {
        super("sv", "Survival mode: map setup, runs and debug");
        addSubCommand(new Corner(survival, 0));
        addSubCommand(new Corner(survival, 1));
        addSubCommand(new RegionCommand(survival));
        addSubCommand(new SpotCommand(survival));
        addSubCommand(new Start(survival));
        addSubCommand(new Stop(survival));
        addSubCommand(new Status(survival));
        addSubCommand(new Debug(survival));
        addSubCommand(new Reload(survival));
        addSubCommand(new Learn(survival));
    }

    private static Vector3d feet(Store<EntityStore> store, Ref<EntityStore> ref) {
        return new Vector3d(store.getComponent(ref, TransformComponent.getComponentType()).getPosition());
    }

    private static void say(PlayerRef player, String text) {
        player.sendMessage(Message.raw(text));
    }

    static class Corner extends AbstractPlayerCommand {
        private final Survival survival;
        private final int corner;

        Corner(Survival survival, int corner) {
            super("pos" + (corner + 1), "Marks corner " + (corner + 1) + " of a region at your feet");
            this.survival = survival;
            this.corner = corner;
        }

        @Override
        protected void execute(CommandContext ctx, Store<EntityStore> store, Ref<EntityStore> ref, PlayerRef playerRef, World world) {
            Vector3d p = feet(store, ref);
            int x = (int) Math.floor(p.x), y = (int) Math.floor(p.y), z = (int) Math.floor(p.z);
            survival.select(playerRef.getUuid(), corner, x, y, z);
            say(playerRef, "Corner " + (corner + 1) + " at " + x + " " + y + " " + z);
        }
    }

    static class RegionCommand extends AbstractCommandCollection {
        RegionCommand(Survival survival) {
            super("region", "Regions: boxes with floor noise, darkness, scent and outdoor");
            addSubCommand(new RegionAdd(survival));
            addSubCommand(new RegionSet(survival));
            addSubCommand(new RegionRemove(survival));
            addSubCommand(new RegionList(survival));
        }
    }

    abstract static class RegionProps extends AbstractPlayerCommand {
        protected final Survival survival;
        protected final RequiredArg<String> nameArg = withRequiredArg("name", "Region name", ArgTypes.STRING);
        private final OptionalArg<Double> floorArg = withOptionalArg("floor", "Footstep noise multiplier: wood 1.3, carpet 0.5, stone 1.1", ArgTypes.DOUBLE);
        private final OptionalArg<Double> darkArg = withOptionalArg("dark", "Darkness 0 (lit) to 1 (pitch black)", ArgTypes.DOUBLE);
        private final OptionalArg<Double> scentArg = withOptionalArg("scent", "Scent persistence multiplier", ArgTypes.DOUBLE);
        private final OptionalArg<Boolean> outdoorArg = withOptionalArg("outdoor", "Moonlit garden: better sight, scent carries, hedges block sight", ArgTypes.BOOLEAN);

        RegionProps(Survival survival, String name, String description) {
            super(name, description);
            this.survival = survival;
        }

        protected void applyProps(CommandContext ctx, MapLayout.Region r) {
            if (ctx.provided(floorArg)) r.floorNoise = floorArg.get(ctx);
            if (ctx.provided(darkArg)) r.darkness = Math.max(0, Math.min(1, darkArg.get(ctx)));
            if (ctx.provided(scentArg)) r.scent = scentArg.get(ctx);
            if (ctx.provided(outdoorArg)) r.outdoor = outdoorArg.get(ctx);
        }
    }

    static class RegionAdd extends RegionProps {
        RegionAdd(Survival survival) {
            super(survival, "add", "Adds (or replaces) a region from pos1 and pos2");
        }

        @Override
        protected void execute(CommandContext ctx, Store<EntityStore> store, Ref<EntityStore> ref, PlayerRef playerRef, World world) {
            int[][] sel = survival.selection(playerRef.getUuid());
            if (sel == null || sel[0] == null || sel[1] == null) {
                say(playerRef, "Mark both corners first: /sv pos1 and /sv pos2.");
                return;
            }
            MapLayout layout = survival.layout(world.getName());
            String name = nameArg.get(ctx);
            MapLayout.Region old = layout.region(name);
            MapLayout.Region r = new MapLayout.Region(name, sel[0][0], sel[0][1], sel[0][2], sel[1][0], sel[1][1], sel[1][2]);
            if (old != null) {
                r.floorNoise = old.floorNoise;
                r.darkness = old.darkness;
                r.scent = old.scent;
                r.outdoor = old.outdoor;
                layout.regions.remove(old);
            }
            applyProps(ctx, r);
            layout.regions.add(r);
            survival.saveLayout(world.getName());
            say(playerRef, (old == null ? "Added " : "Replaced ") + r.describe());
        }
    }

    static class RegionSet extends RegionProps {
        RegionSet(Survival survival) {
            super(survival, "set", "Changes a region's floor noise, darkness, scent or outdoor flag");
        }

        @Override
        protected void execute(CommandContext ctx, Store<EntityStore> store, Ref<EntityStore> ref, PlayerRef playerRef, World world) {
            MapLayout.Region r = survival.layout(world.getName()).region(nameArg.get(ctx));
            if (r == null) {
                say(playerRef, "No region " + nameArg.get(ctx) + ". /sv region list");
                return;
            }
            applyProps(ctx, r);
            survival.saveLayout(world.getName());
            say(playerRef, "Updated " + r.describe());
        }
    }

    static class RegionRemove extends AbstractPlayerCommand {
        private final Survival survival;
        private final RequiredArg<String> nameArg = withRequiredArg("name", "Region name", ArgTypes.STRING);

        RegionRemove(Survival survival) {
            super("remove", "Removes a region");
            this.survival = survival;
        }

        @Override
        protected void execute(CommandContext ctx, Store<EntityStore> store, Ref<EntityStore> ref, PlayerRef playerRef, World world) {
            MapLayout layout = survival.layout(world.getName());
            MapLayout.Region r = layout.region(nameArg.get(ctx));
            if (r == null) {
                say(playerRef, "No region " + nameArg.get(ctx));
                return;
            }
            layout.regions.remove(r);
            survival.saveLayout(world.getName());
            say(playerRef, "Removed region " + r.name);
        }
    }

    static class RegionList extends AbstractPlayerCommand {
        private final Survival survival;

        RegionList(Survival survival) {
            super("list", "Lists this world's regions and the one you stand in");
            this.survival = survival;
        }

        @Override
        protected void execute(CommandContext ctx, Store<EntityStore> store, Ref<EntityStore> ref, PlayerRef playerRef, World world) {
            MapLayout layout = survival.layout(world.getName());
            Vector3d p = feet(store, ref);
            MapLayout.Region here = layout.regionAt(p.x, p.y, p.z);
            say(playerRef, layout.regions.size() + " region(s) in " + world.getName() + ", you are in " + (here == null ? "none" : here.name));
            for (MapLayout.Region r : layout.regions) say(playerRef, " - " + r.describe());
        }
    }

    static class SpotCommand extends AbstractCommandCollection {
        SpotCommand(Survival survival) {
            super("spot", "Spots: hide, door, lure, brazier, key, exit, den, start, point");
            addSubCommand(new SpotAdd(survival));
            addSubCommand(new SpotRemove(survival));
            addSubCommand(new SpotList(survival));
        }
    }

    static class SpotAdd extends AbstractPlayerCommand {
        private final Survival survival;
        private final RequiredArg<String> typeArg = withRequiredArg("type", String.join(", ", MapLayout.SPOT_TYPES), ArgTypes.STRING);
        private final OptionalArg<String> kindArg = withOptionalArg("kind", "Hiding place kind: wardrobe, chest, table...", ArgTypes.STRING);
        private final OptionalArg<Double> radiusArg = withOptionalArg("radius", "Trigger radius (default from survival.properties)", ArgTypes.DOUBLE);

        SpotAdd(Survival survival) {
            super("add", "Adds a spot at your feet");
            this.survival = survival;
        }

        @Override
        protected void execute(CommandContext ctx, Store<EntityStore> store, Ref<EntityStore> ref, PlayerRef playerRef, World world) {
            String type = typeArg.get(ctx).toLowerCase();
            if (!MapLayout.SPOT_TYPES.contains(type)) {
                say(playerRef, "Unknown type " + type + ". Types: " + String.join(", ", MapLayout.SPOT_TYPES));
                return;
            }
            Vector3d p = feet(store, ref);
            MapLayout.Spot s = new MapLayout.Spot(type, ctx.provided(kindArg) ? kindArg.get(ctx).toLowerCase() : "",
                    Math.round(p.x * 10) / 10.0, Math.round(p.y * 10) / 10.0, Math.round(p.z * 10) / 10.0,
                    ctx.provided(radiusArg) ? radiusArg.get(ctx) : 0);
            MapLayout layout = survival.layout(world.getName());
            layout.spots.add(s);
            survival.saveLayout(world.getName());
            MapLayout.Region r = layout.regionAt(p.x, p.y, p.z);
            say(playerRef, "Added " + s.describe() + (r == null ? " (outside every region)" : " in " + r.name));
        }
    }

    static class SpotRemove extends AbstractPlayerCommand {
        private final Survival survival;

        SpotRemove(Survival survival) {
            super("remove", "Removes the spot nearest you, within 3 blocks");
            this.survival = survival;
        }

        @Override
        protected void execute(CommandContext ctx, Store<EntityStore> store, Ref<EntityStore> ref, PlayerRef playerRef, World world) {
            MapLayout layout = survival.layout(world.getName());
            Vector3d p = feet(store, ref);
            MapLayout.Spot nearest = null;
            for (MapLayout.Spot s : layout.spots) {
                if (s.distanceTo(p.x, p.y, p.z) <= 3 && (nearest == null || s.distanceTo(p.x, p.y, p.z) < nearest.distanceTo(p.x, p.y, p.z))) nearest = s;
            }
            if (nearest == null) {
                say(playerRef, "No spot within 3 blocks.");
                return;
            }
            layout.spots.remove(nearest);
            survival.saveLayout(world.getName());
            say(playerRef, "Removed " + nearest.describe());
        }
    }

    static class SpotList extends AbstractPlayerCommand {
        private final Survival survival;

        SpotList(Survival survival) {
            super("list", "Lists this world's spots, nearest first");
            this.survival = survival;
        }

        @Override
        protected void execute(CommandContext ctx, Store<EntityStore> store, Ref<EntityStore> ref, PlayerRef playerRef, World world) {
            MapLayout layout = survival.layout(world.getName());
            Vector3d p = feet(store, ref);
            say(playerRef, layout.spots.size() + " spot(s) in " + world.getName() + ", saved in " + survival.mapFile(world.getName()));
            layout.spots.stream()
                    .sorted((a, b) -> Double.compare(a.distanceTo(p.x, p.y, p.z), b.distanceTo(p.x, p.y, p.z)))
                    .forEach(s -> {
                        MapLayout.Region r = layout.regionAt(s.x, s.y, s.z);
                        say(playerRef, String.format(" - %s, %.0f blocks%s", s.describe(), s.distanceTo(p.x, p.y, p.z), r == null ? "" : ", " + r.name));
                    });
        }
    }

    static class Start extends AbstractPlayerCommand {
        private final Survival survival;

        Start(Survival survival) {
            super("start", "Starts a run in this world (stops the current one)");
            this.survival = survival;
        }

        @Override
        protected void execute(CommandContext ctx, Store<EntityStore> store, Ref<EntityStore> ref, PlayerRef playerRef, World world) {
            say(playerRef, survival.start(world, store, ref, playerRef));
        }
    }

    static class Stop extends AbstractPlayerCommand {
        private final Survival survival;

        Stop(Survival survival) {
            super("stop", "Stops the run in this world and removes the werewolf");
            this.survival = survival;
        }

        @Override
        protected void execute(CommandContext ctx, Store<EntityStore> store, Ref<EntityStore> ref, PlayerRef playerRef, World world) {
            say(playerRef, survival.stop(world, store, "stopped by command") ? "Run stopped." : "No run in this world.");
        }
    }

    static class Status extends AbstractPlayerCommand {
        private final Survival survival;

        Status(Survival survival) {
            super("status", "Shows the run: tension, director phase, werewolf mode, seals");
            this.survival = survival;
        }

        @Override
        protected void execute(CommandContext ctx, Store<EntityStore> store, Ref<EntityStore> ref, PlayerRef playerRef, World world) {
            SurvivalRun run = survival.run(world.getName());
            if (run == null) {
                say(playerRef, "No run in this world. /sv start");
                return;
            }
            say(playerRef, String.format("tension %.2f, %s, werewolf %s, seals %d/%d", run.director().tension(),
                    run.director().phase(), run.brain().mode(), run.keysFound(), run.keysNeeded()));
        }
    }

    static class Debug extends AbstractPlayerCommand {
        private final Survival survival;

        Debug(Survival survival) {
            super("debug", "Toggles the debug overlay: region outlines, werewolf mode and target, tension");
            this.survival = survival;
        }

        @Override
        protected void execute(CommandContext ctx, Store<EntityStore> store, Ref<EntityStore> ref, PlayerRef playerRef, World world) {
            say(playerRef, "Survival debug overlay " + (survival.toggleDebug(world.getName()) ? "on" : "off"));
        }
    }

    static class Reload extends AbstractPlayerCommand {
        private final Survival survival;

        Reload(Survival survival) {
            super("reload", "Reloads survival.properties and the map files");
            this.survival = survival;
        }

        @Override
        protected void execute(CommandContext ctx, Store<EntityStore> store, Ref<EntityStore> ref, PlayerRef playerRef, World world) {
            if (survival.run(world.getName()) != null) {
                say(playerRef, "Stop the run first (/sv stop): a reload swaps the map under it.");
                return;
            }
            try {
                say(playerRef, survival.reload());
            } catch (IllegalStateException e) {
                say(playerRef, "Not reloaded: " + e.getMessage());
            }
        }
    }

    static class Learn extends AbstractPlayerCommand {
        private final Survival survival;
        private final OptionalArg<Boolean> resetArg = withOptionalArg("reset", "true forgets everything it learned about you", ArgTypes.BOOLEAN);

        Learn(Survival survival) {
            super("learn", "Shows what the werewolf learned about you");
            this.survival = survival;
        }

        @Override
        protected void execute(CommandContext ctx, Store<EntityStore> store, Ref<EntityStore> ref, PlayerRef playerRef, World world) {
            if (ctx.provided(resetArg) && resetArg.get(ctx)) {
                survival.forget(playerRef.getUuid());
                say(playerRef, "The werewolf forgot how you play.");
                return;
            }
            say(playerRef, survival.learning(playerRef.getUuid()).describe());
        }
    }
}
