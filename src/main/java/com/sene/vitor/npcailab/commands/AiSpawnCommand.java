package com.sene.vitor.npcailab.commands;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.math.vector.Rotation3f;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.arguments.system.OptionalArg;
import com.hypixel.hytale.server.core.command.system.arguments.types.ArgTypes;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractPlayerCommand;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.npc.NPCPlugin;
import org.joml.Vector3d;


public class AiSpawnCommand extends AbstractPlayerCommand {

    private final OptionalArg<String> roleArg =
            withOptionalArg("role", "Role to spawn (default Lab_Wolf)", ArgTypes.STRING);
    private final OptionalArg<String> groupArg =
            withOptionalArg("group", "Flock to spawn with it: Pack_Small, Group_Small, Group_Medium, Group_Large",
                    ArgTypes.STRING);

    public AiSpawnCommand() {
        super("aispawn", "Spawns a test NPC in front of you");
    }

    @Override
    protected void execute(CommandContext ctx, Store<EntityStore> store, Ref<EntityStore> ref,
                           PlayerRef playerRef, World world) {

        TransformComponent t = store.getComponent(ref, TransformComponent.getComponentType());
        Vector3d pos = t.getPosition();
        Vector3d spawnPos = new Vector3d(pos.x + 3, pos.y, pos.z);

        String role = ctx.provided(roleArg) ? roleArg.get(ctx) : "Lab_Wolf";
        String group = ctx.provided(groupArg) ? groupArg.get(ctx) : null;
        var result = NPCPlugin.get().spawnNPC(store, role, group, spawnPos, new Rotation3f(0f, 0f, 0f));

        if (result == null) {
            playerRef.sendMessage(Message.raw("Failed to spawn " + role));
            return;
        }
        playerRef.sendMessage(Message.raw("Spawned " + role + (group == null ? "" : " with flock " + group)));
    }
}
