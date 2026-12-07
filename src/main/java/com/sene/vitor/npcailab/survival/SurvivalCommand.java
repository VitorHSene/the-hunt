package com.sene.vitor.npcailab.survival;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.math.iterator.BlockIterator;
import com.hypixel.hytale.math.vector.Rotation3f;
import com.hypixel.hytale.math.vector.Transform;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.asset.type.item.config.Item;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.arguments.system.OptionalArg;
import com.hypixel.hytale.server.core.command.system.arguments.system.RequiredArg;
import com.hypixel.hytale.server.core.command.system.arguments.types.ArgTypes;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractCommandCollection;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractPlayerCommand;
import com.hypixel.hytale.server.core.command.system.basecommands.CommandBase;
import com.hypixel.hytale.server.core.modules.entity.component.HeadRotation;
import com.hypixel.hytale.server.core.modules.entity.component.ModelComponent;
import com.hypixel.hytale.server.core.modules.entity.teleport.Teleport;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.sene.vitor.npcailab.survival.MapLayout.Spot;
import com.sene.vitor.npcailab.survival.MapLayout.Type;
import org.joml.Vector3d;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

final class SurvivalCommand extends AbstractCommandCollection {

    private final SurvivalMode mode;
    private final MapInstaller installer;

    SurvivalCommand(SurvivalMode mode, MapInstaller installer) {
        super("sv", "Survival mode: /sv play to play, /sv leave to give up");
        this.mode = mode;
        this.installer = installer;
        setPermissionGroups("hytale:Adventurer");
        addSubCommand(new Play());
        addSubCommand(new Bug());
        addSubCommand(new Leave());
        addSubCommand(new Start());
        addSubCommand(new Reset());
        addSubCommand(new Caught());
        addSubCommand(new End());
        addSubCommand(new Status());
        addSubCommand(new Place());
        addSubCommand(new Remove());
        addSubCommand(new ListSpots());
        addSubCommand(new Tp());
        addSubCommand(new Debug());
        addSubCommand(new Scan());
        addSubCommand(new Give());
        addSubCommand(new Shot());
        addSubCommand(new Reload());
        addSubCommand(new Furnish());
        addSubCommand(new Export());
    }



    private static void reply(CommandContext ctx, String text) {
        ctx.sendMessage(Message.raw(text));
    }



    private final class Play extends AbstractPlayerCommand {
        Play() { super("play", "Open the survival Play screen"); setPermissionGroups("hytale:Adventurer"); }

        @Override
        protected void execute(CommandContext ctx, Store<EntityStore> store, Ref<EntityStore> ref, PlayerRef player,
                World world) {
            mode.openPlay(player);
        }
    }

    private final class Leave extends AbstractPlayerCommand {
        Leave() { super("leave", "Give up the current match or leave the queue"); setPermissionGroups("hytale:Adventurer"); }

        @Override
        protected void execute(CommandContext ctx, Store<EntityStore> store, Ref<EntityStore> ref, PlayerRef player,
                World world) {
            UUID uuid = player.getUuid();
            mode.match().dequeue(uuid);
            if (uuid.equals(mode.match().player())) {
                mode.onWorld(() -> mode.reset(player.getUsername() + " left the match", true));
                reply(ctx, "You left the match.");
            } else {
                reply(ctx, "You are not in a match (and no longer queued).");
            }
        }
    }


    private final class Start extends CommandBase {
        private final OptionalArg<PlayerRef> who = withOptionalArg("player",
                "Player to start a match for (default: you)", ArgTypes.PLAYER_REF);

        Start() { super("start", "Start a match now, skipping the Play screen"); setPermissionGroups("OP"); }

        @Override
        protected void executeSync(CommandContext ctx) {
            UUID uuid = ctx.provided(who) ? who.get(ctx).getUuid() : ctx.isPlayer() ? ctx.sender().getUuid() : null;
            if (uuid == null) {
                reply(ctx, "Usage: /sv start <player>");
                return;
            }
            mode.onWorld(() -> {
                String result = mode.begin(uuid);
                mode.log("start: %s", result);
                reply(ctx, result);
            });
        }
    }

    private final class Reset extends CommandBase {
        Reset() { super("reset", "End any match and go back to the lobby"); setPermissionGroups("OP"); }

        @Override
        protected void executeSync(CommandContext ctx) {
            mode.onWorld(() -> {
                mode.reset("admin reset", true);
                reply(ctx, "Survival reset to LOBBY.");
            });
        }
    }

    private final class Caught extends CommandBase {
        private final OptionalArg<PlayerRef> who = withOptionalArg("player",
                "Player to catch (default: the match player)", ArgTypes.PLAYER_REF);

        Caught() { super("caught", "Test: the hunter catches the match player (same as Survival.caught)"); setPermissionGroups("OP"); }

        @Override
        protected void executeSync(CommandContext ctx) {
            UUID uuid = ctx.provided(who) ? who.get(ctx).getUuid() : mode.match().player();
            if (uuid == null) {
                reply(ctx, "No match running.");
                return;
            }
            Survival.caught(uuid);
            reply(ctx, "Caught sent for " + uuid + ".");
        }
    }

    private final class End extends CommandBase {
        private final RequiredArg<String> how = withRequiredArg("outcome", "caught, escaped or boss", ArgTypes.STRING);

        End() { super("end", "Test: end the match with an outcome"); setPermissionGroups("OP"); }

        @Override
        protected void executeSync(CommandContext ctx) {
            Match.Outcome o = switch (how.get(ctx).toLowerCase()) {
                case "caught" -> Match.Outcome.CAUGHT;
                case "escaped", "escape" -> Match.Outcome.ESCAPED;
                case "boss", "boss_unlocked" -> Match.Outcome.BOSS_UNLOCKED;
                default -> null;
            };
            if (o == null) {
                reply(ctx, "Outcome is caught, escaped or boss.");
                return;
            }
            mode.onWorld(() -> mode.end(o, "admin command"));
            reply(ctx, "Ending with " + o + ".");
        }
    }

    private final class Status extends CommandBase {
        Status() { super("status", "Match state, player, keys and queue"); setPermissionGroups("OP"); }

        @Override
        protected void executeSync(CommandContext ctx) {
            Match m = mode.match();
            PlayerRef p = m.player() == null ? null : Universe.get().getPlayer(m.player());
            String text = String.format("survival: map ready %s, state %s, player %s, keys %d/%d, queued %d, layout %d spots, hunter %s",
                    mode.mapReady(), m.state(), p == null ? "-" : p.getUsername(), m.keysFound(), m.keysNeeded(), m.queued(),
                    mode.layout().spots.size(), mode.config().hunter);
            mode.log("%s", text);
            reply(ctx, text);
        }
    }


    private final class Place extends AbstractPlayerCommand {
        private final RequiredArg<String> type = withRequiredArg("type",
                "hide key throwable food bats start lobby secret door den", ArgTypes.STRING);
        private final OptionalArg<String> kind = withOptionalArg("kind",
                "hide: wardrobe bed table crawl chest; door: size like 2x3x1; throwable: block id", ArgTypes.STRING);
        private final OptionalArg<Boolean> look = withOptionalArg("look",
                "true: at the block you look at instead of where you stand", ArgTypes.BOOLEAN);

        Place() { super("place", "Add an interactable at your feet or at the block you look at"); setPermissionGroups("OP"); }

        @Override
        protected void execute(CommandContext ctx, Store<EntityStore> store, Ref<EntityStore> ref, PlayerRef player,
                World world) {
            Type t;
            try {
                t = Type.valueOf(type.get(ctx).toLowerCase());
            } catch (IllegalArgumentException e) {
                reply(ctx, "Unknown type. Types: " + Arrays.toString(Type.values()));
                return;
            }
            String k = ctx.provided(kind) ? kind.get(ctx) : "";
            boolean atLook = ctx.provided(look) && look.get(ctx);
            Vector3d feet = SurvivalFx.position(store, ref);
            HeadRotation head = store.getComponent(ref, HeadRotation.getComponentType());
            float yaw = head == null ? 0f : head.getRotation().yaw();
            int[] cell = {(int) Math.floor(feet.x), (int) Math.floor(feet.y), (int) Math.floor(feet.z)};
            String hitBlock = "";
            if (atLook) {
                int[] hit = lookedAt(store, ref, world, feet, head);
                if (hit == null) {
                    reply(ctx, "No block in reach where you look.");
                    return;
                }
                hitBlock = MapBlocks.blockAt(world, hit[0], hit[1], hit[2]);
                boolean on = t == Type.key || t == Type.throwable || t == Type.food;
                cell = on ? new int[]{hit[0], hit[1] + 1, hit[2]} : hit;
                yaw += (float) Math.PI;
            }
            Spot s = new Spot(t, k, cell[0] + 0.5, cell[1], cell[2] + 0.5);
            s.yaw = yaw;
            switch (t) {
                case hide -> {
                    if (s.kind.isEmpty()) s.kind = MapLayout.hideKindOf(hitBlock);
                    if (!MapLayout.HIDE_KINDS.contains(s.kind)) {
                        reply(ctx, "Hide kind is one of " + MapLayout.HIDE_KINDS + " (look at furniture to guess it).");
                        return;
                    }
                }
                case key -> s.kind = MapLayout.floorOf(cell[1] - mode.config().mapOriginY);
                case throwable -> {
                    s.block = s.kind.isEmpty() ? mode.config().throwableBlock : s.kind;
                    s.kind = "";
                }
                case door -> {
                    int[] size = MapLayout.parseSize(s.kind);
                    if (size == null) {
                        reply(ctx, "Door size is WxHxD from the cell you stand in, along +x +y +z, like 2x3x1.");
                        return;
                    }
                    s.x = cell[0];
                    s.z = cell[2];
                    s.sx = size[0];
                    s.sy = size[1];
                    s.sz = size[2];
                    s.kind = "";
                    String inBox = MapBlocks.blockAt(world, cell[0], cell[1], cell[2]);
                    s.block = inBox != null && inBox.contains("Door") ? "" : mode.config().doorBlock;
                }
                default -> {}
            }
            mode.layout().spots.add(s);
            mode.saveLayout();
            mode.log("edit: %s placed %s", player.getUsername(), s.describe());
            reply(ctx, "Placed " + s.describe() + ". " + mode.layout().spots(t).size() + " " + t + " spots now.");
        }
    }

    private static int[] lookedAt(Store<EntityStore> store, Ref<EntityStore> ref, World world, Vector3d feet,
            HeadRotation head) {
        if (head == null) return null;
        double eye = ModelComponent.getEyeHeight(ref, store);
        Vector3d from = new Vector3d(feet.x, feet.y + eye, feet.z);
        Vector3d dir = Transform.getDirection(head.getRotation().pitch(), head.getRotation().yaw());
        Vector3d to = new Vector3d(from).add(dir.x * 8, dir.y * 8, dir.z * 8);
        int[][] hit = {null};
        BlockIterator.iterateFromTo(from.x, from.y, from.z, to.x, to.y, to.z, (x, y, z, a, b, c, d, e, f) -> {
            String id = MapBlocks.blockAt(world, x, y, z);
            if (id != null && !id.equals("Empty") && !id.equals("Barrier")) {
                hit[0] = new int[]{x, y, z};
                return false;
            }
            return true;
        });
        return hit[0];
    }

    private final class Remove extends AbstractPlayerCommand {
        private final OptionalArg<String> type = withOptionalArg("type", "Only spots of this type", ArgTypes.STRING);

        Remove() { super("remove", "Remove the nearest interactable within 3 blocks"); setPermissionGroups("OP"); }

        @Override
        protected void execute(CommandContext ctx, Store<EntityStore> store, Ref<EntityStore> ref, PlayerRef player,
                World world) {
            Vector3d p = SurvivalFx.position(store, ref);
            String only = ctx.provided(type) ? type.get(ctx).toLowerCase() : null;
            Spot best = mode.layout().spots.stream()
                    .filter(s -> only == null || s.type.name().equals(only))
                    .filter(s -> s.distanceTo(p.x, p.y, p.z) <= 3)
                    .min(Comparator.comparingDouble(s -> s.distanceTo(p.x, p.y, p.z))).orElse(null);
            if (best == null) {
                reply(ctx, "Nothing within 3 blocks.");
                return;
            }
            mode.layout().spots.remove(best);
            mode.saveLayout();
            mode.log("edit: %s removed %s", player.getUsername(), best.describe());
            reply(ctx, "Removed " + best.describe() + ".");
        }
    }

    private final class ListSpots extends CommandBase {
        private final OptionalArg<String> type = withOptionalArg("type", "Only spots of this type", ArgTypes.STRING);

        ListSpots() { super("list", "Count the layout's interactables and list them"); setPermissionGroups("OP"); }

        @Override
        protected void executeSync(CommandContext ctx) {
            String only = ctx.provided(type) ? type.get(ctx).toLowerCase() : null;
            StringBuilder sb = new StringBuilder("Layout " + mode.layoutFile().getFileName() + ":");
            for (Type t : Type.values()) {
                List<Spot> list = mode.layout().spots(t);
                if (only != null && !t.name().equals(only)) continue;
                sb.append("\n ").append(t).append(": ").append(list.size());
                if (only != null) for (int i = 0; i < list.size(); i++) {
                    sb.append("\n  ").append(i).append(". ").append(list.get(i).describe());
                    if (mode.match().remainingKeys().contains(list.get(i))) sb.append("  <- this match");
                }
            }
            sb.append("\n intro shots: ").append(mode.layout().intro.size());
            mode.log("%s", sb.toString().replace("\n", " |"));
            reply(ctx, sb.toString());
        }
    }

    private final class Tp extends AbstractPlayerCommand {
        private final RequiredArg<String> type = withRequiredArg("type", "Spot type", ArgTypes.STRING);
        private final OptionalArg<Integer> index = withOptionalArg("index", "Which one, from /sv list <type>",
                ArgTypes.INTEGER);

        Tp() { super("tp", "Teleport to an interactable"); setPermissionGroups("OP"); }

        @Override
        protected void execute(CommandContext ctx, Store<EntityStore> store, Ref<EntityStore> ref, PlayerRef player,
                World world) {
            List<Spot> list = mode.layout().spots.stream().filter(s -> s.type.name().equals(type.get(ctx).toLowerCase())).toList();
            int i = ctx.provided(index) ? index.get(ctx) : 0;
            World w = mode.world();
            if (i < 0 || i >= list.size() || w == null) {
                reply(ctx, "No such spot (" + list.size() + " of that type).");
                return;
            }
            Spot s = list.get(i);
            store.putComponent(ref, Teleport.getComponentType(),
                    Teleport.createForPlayer(w, new Vector3d(s.x, s.y, s.z),
                            new Rotation3f(0f, s.yaw, 0f)));
            reply(ctx, "To " + s.describe() + ".");
        }
    }

    private final class Bug extends AbstractPlayerCommand {
        private final RequiredArg<String> note = withRequiredArg("note", "What is wrong here", ArgTypes.GREEDY_STRING);

        Bug() { super("bug", "Note a map problem where you stand and look (survival/bugs.txt)"); setPermissionGroups("OP"); }

        @Override
        protected void execute(CommandContext ctx, Store<EntityStore> store, Ref<EntityStore> ref, PlayerRef player,
                World world) {
            Vector3d feet = SurvivalFx.position(store, ref);
            HeadRotation head = store.getComponent(ref, HeadRotation.getComponentType());
            if (feet == null) return;
            int[] hit = lookedAt(store, ref, world, feet, head);
            String line = String.format("%s | at %.1f %.1f %.1f | yaw %.0f pitch %.0f | aiming %s | %s%n",
                    LocalDateTime.now().withNano(0),
                    feet.x, feet.y, feet.z, head == null ? 0 : Math.toDegrees(head.getRotation().yaw()), head == null ? 0 : Math.toDegrees(head.getRotation().pitch()),
                    hit == null ? "nothing within 8" : hit[0] + " " + hit[1] + " " + hit[2] + " " + MapBlocks.blockAt(world, hit[0], hit[1], hit[2]), note.get(ctx));
            try {
                Path file = mode.dataDir().resolve("bugs.txt");
                Files.createDirectories(file.getParent());
                Files.writeString(file, line, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            } catch (IOException e) {
                reply(ctx, "Could not write bugs.txt: " + e.getMessage());
                return;
            }
            mode.log("bug: %s", line.trim());
            reply(ctx, "Noted: " + line.trim());
        }
    }

    private final class Debug extends AbstractPlayerCommand {
        Debug() { super("debug", "Toggle the layout overlay: coloured particles on every spot and a list of the "
                + "nearest"); setPermissionGroups("OP"); }

        @Override
        protected void execute(CommandContext ctx, Store<EntityStore> store, Ref<EntityStore> ref, PlayerRef player,
                World world) {
            boolean on = mode.toggleOverlay(player.getUuid());
            mode.log("overlay: %s for %s", on ? "on" : "off", player.getUsername());
            reply(ctx, "Layout overlay " + (on ? "on" : "off") + ". Colours: hide blue, key gold, throwable orange, "
                    + "food green, bats purple, start white, secret cyan, door red, den dark red.");
        }
    }

    private final class Scan extends CommandBase {
        Scan() { super("scan", "Replace the layout with the scan's proposal (survival/<map>.proposed.json, else the "
                + "bundled one)"); setPermissionGroups("OP"); }

        @Override
        protected void executeSync(CommandContext ctx) {
            Path local = mode.dataDir().resolve(mode.config().mapName + ".proposed.json");
            MapLayout proposed;
            String from;
            try {
                if (Files.exists(local)) {
                    proposed = MapLayout.load(local);
                    from = local.toString();
                } else {
                    String res = "/survival/maps/" + mode.config().mapName + ".layout.json";
                    try (var in = SurvivalCommand.class.getResourceAsStream(res); var r = new InputStreamReader(in)) {
                        proposed = MapLayout.parse(r);
                    }
                    from = "bundled " + res;
                }
                Path backup = mode.layoutFile().resolveSibling(mode.config().mapName + ".json.bak");
                if (Files.exists(mode.layoutFile())) Files.copy(mode.layoutFile(), backup,
                        StandardCopyOption.REPLACE_EXISTING);
            } catch (Exception e) {
                reply(ctx, "Scan proposal not applied: " + e.getMessage());
                return;
            }
            if (proposed.intro.isEmpty()) proposed.intro = mode.layout().intro;
            proposed.save(mode.layoutFile());
            mode.reload();
            mode.log("scan: applied %s (%d spots); the previous layout is in %s.json.bak", from,
                    proposed.spots.size(), mode.config().mapName);
            reply(ctx, "Applied " + from + ": " + proposed.spots.size() + " spots. Old layout backed up.");
        }
    }

    private final class Give extends AbstractPlayerCommand {
        private final RequiredArg<String> what = withRequiredArg("what",
                "wardrobe bed table chest pot key torch door reward, or an item id", ArgTypes.STRING);

        Give() { super("give", "Give yourself an interactable block or item to place by hand"); setPermissionGroups("OP"); }

        @Override
        protected void execute(CommandContext ctx, Store<EntityStore> store, Ref<EntityStore> ref, PlayerRef player,
                World world) {
            SurvivalConfig c = mode.config();
            String w = what.get(ctx);
            List<String> items = switch (w.toLowerCase()) {
                case "pot", "throwable" -> List.of(c.throwableBlock);
                case "key" -> List.of(c.keyItem);
                case "torch" -> List.of(c.torchItem);
                case "door" -> List.of(c.doorBlock);
                case "reward" -> Arrays.stream(c.rewardItems.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
                default -> {
                    String furniture = Arrays.stream(c.hideFurniture.split(",")).map(String::trim)
                            .filter(e -> e.startsWith(w.toLowerCase() + "=")).map(e -> e.substring(e.indexOf('=') + 1)).findFirst().orElse(null);
                    yield List.of(furniture != null ? furniture : w);
                }
            };
            for (String id : items) {
                if (Item.getAssetMap().getAsset(id) == null) {
                    reply(ctx, "No item " + id + ".");
                    continue;
                }
                PlayerKit.give(store, ref, id, 1);
                reply(ctx, "Gave " + id + ".");
            }
        }
    }

    private final class Shot extends AbstractPlayerCommand {
        private final RequiredArg<String> action = withRequiredArg("action", "add, clear or play", ArgTypes.STRING);
        private final OptionalArg<Double> seconds = withOptionalArg("seconds",
                "add: seconds to reach this shot from the previous one", ArgTypes.DOUBLE);

        Shot() { super("shot", "Intro camera: add a shot from where you look, clear them, or play the intro"); setPermissionGroups("OP"); }

        @Override
        protected void execute(CommandContext ctx, Store<EntityStore> store, Ref<EntityStore> ref, PlayerRef player,
                World world) {
            MapLayout l = mode.layout();
            switch (action.get(ctx).toLowerCase()) {
                case "add" -> {
                    Vector3d feet = SurvivalFx.position(store, ref);
                    HeadRotation head = store.getComponent(ref, HeadRotation.getComponentType());
                    double eye = ModelComponent.getEyeHeight(ref, store);
                    Vector3d dir = Transform.getDirection(head.getRotation().pitch(), head.getRotation().yaw());
                    double sec = ctx.provided(seconds) ? seconds.get(ctx) : 4;
                    l.intro.add(new MapLayout.Shot(feet.x, feet.y + eye, feet.z, feet.x + dir.x * 10,
                            feet.y + eye + dir.y * 10, feet.z + dir.z * 10, sec));
                    mode.saveLayout();
                    reply(ctx, "Shot " + l.intro.size() + " added (" + sec + "s).");
                }
                case "clear" -> {
                    l.intro.clear();
                    mode.saveLayout();
                    reply(ctx, "Intro shots cleared.");
                }
                case "play" -> {
                    double sec = IntroCinematic.play(player, l.intro,
                            () -> mode.log("intro preview: finished for %s", player.getUsername()));
                    reply(ctx, "Playing " + l.intro.size() + " shots, " + Math.round(sec) + "s.");
                }
                default -> reply(ctx, "add, clear or play.");
            }
        }
    }

    private final class Furnish extends CommandBase {
        Furnish() { super("furnish", "Place every spot's block (wardrobes, chests, pots) now, as a match start does"); setPermissionGroups("OP"); }

        @Override
        protected void executeSync(CommandContext ctx) {
            World w = mode.world();
            if (w == null) {
                reply(ctx, "No survival world.");
                return;
            }
            mode.onWorld(() -> mode.furnish(w).thenRun(() -> reply(ctx,
                    "Spot blocks placed; see the log for counts.")));
        }
    }

    private final class Export extends CommandBase {
        Export() { super("export", "Save the map as it stands in the world (hand edits included) as "
                + "survival/<map>.export.prefab.json"); setPermissionGroups("OP"); }

        @Override
        protected void executeSync(CommandContext ctx) {
            World w = mode.world();
            if (w == null || !mode.mapReady()) {
                reply(ctx, "The survival map is not ready.");
                return;
            }
            reply(ctx, "Exporting the map; this takes a few seconds.");
            installer.export(w).whenComplete((path, e) -> {
                if (e != null) mode.warn("export failed: %s", e);
                reply(ctx, e != null ? "Export failed: " + e.getMessage() : "Exported to " + path + ".");
            });
        }
    }

    private final class Reload extends CommandBase {
        Reload() { super("reload", "Reload survival.properties and the layout"); setPermissionGroups("OP"); }

        @Override
        protected void executeSync(CommandContext ctx) {
            reply(ctx, mode.reload());
        }
    }

}
