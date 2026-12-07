package com.sene.vitor.npcailab.werewolf.debug;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.arguments.system.RequiredArg;
import com.hypixel.hytale.server.core.command.system.arguments.types.ArgTypes;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractCommandCollection;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractPlayerCommand;
import com.hypixel.hytale.server.core.command.system.basecommands.CommandBase;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.sene.vitor.npcailab.survival.Survival;
import com.sene.vitor.npcailab.werewolf.Werewolf;
import com.sene.vitor.npcailab.werewolf.WolfDread;

import java.util.function.Supplier;

public final class FxCommand extends AbstractCommandCollection {

    public FxCommand(Werewolf wolf) {
        super("fx", "Horror effects: test <effect>, dry <effect>, reload, assets");
        setPermissionGroups("OP");
        addSubCommand(new Test(wolf));
        addSubCommand(new Dry(wolf));
        addSubCommand(new Simple("reload", "Reload werewolf.properties (the fx* keys)", () -> wolf.reload()));
        addSubCommand(new Simple("assets", "Check every fx sound and camera effect id",
                () -> "fx assets: " + wolf.dread().assets()));
    }

    private static final class Test extends AbstractPlayerCommand {
        private final Werewolf wolf;
        private final RequiredArg<String> effect;

        Test(Werewolf wolf) {
            super("test", "Play one effect on yourself: " + WolfDread.TESTS);
            setPermissionGroups("OP");
            this.wolf = wolf;
            this.effect = withRequiredArg("effect", WolfDread.TESTS, ArgTypes.STRING);
        }

        @Override
        protected void execute(CommandContext ctx, Store<EntityStore> store, Ref<EntityStore> ref, PlayerRef player,
                World world) {
            ctx.sendMessage(Message.raw(wolf.dread().test(player, world, ctx.get(effect))));
        }
    }

    private static final class Dry extends CommandBase {
        private final Werewolf wolf;
        private final RequiredArg<String> effect;

        Dry(Werewolf wolf) {
            super("dry", "Run a test with no player: logs what each effect would do");
            setPermissionGroups("OP");
            this.wolf = wolf;
            this.effect = withRequiredArg("effect", WolfDread.TESTS, ArgTypes.STRING);
        }

        @Override
        protected void executeSync(CommandContext ctx) {
            World w = Survival.world();
            String reply = w == null ? "No survival world." : wolf.dread().test(null, w, ctx.get(effect));
            wolf.log("fx dry: %s", reply);
            ctx.sendMessage(Message.raw(reply));
        }
    }

    private static final class Simple extends CommandBase {
        private final Supplier<String> action;

        Simple(String name, String description, Supplier<String> action) {
            super(name, description);
            setPermissionGroups("OP");
            this.action = action;
        }

        @Override
        protected void executeSync(CommandContext ctx) {
            String reply = action.get();
            Werewolf.get().log("%s", reply);
            ctx.sendMessage(Message.raw(reply));
        }
    }
}
