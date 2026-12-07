package com.sene.vitor.npcailab.survival;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.MovementSettings;
import com.hypixel.hytale.protocol.packets.interface_.HudComponent;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.entity.entities.player.movement.MovementManager;
import com.hypixel.hytale.server.core.inventory.InventoryComponent;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.modules.entitystats.EntityStatMap;
import com.hypixel.hytale.server.core.modules.entitystats.asset.DefaultEntityStatTypes;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.sene.vitor.npcailab.config.SensesConfig;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

final class PlayerKit {

    private PlayerKit() {}

    static void refill(Store<EntityStore> store, Ref<EntityStore> ref) {
        EntityStatMap stats = store.getComponent(ref, EntityStatMap.getComponentType());
        if (stats == null) return;
        stats.maximizeStatValue(DefaultEntityStatTypes.getHealth());
        stats.maximizeStatValue(DefaultEntityStatTypes.getStamina());
    }

    static void setVanillaHud(PlayerRef playerRef, String components) {
        Ref<EntityStore> ref = playerRef.getReference();
        if (ref == null || !ref.isValid()) return;
        Player player = ref.getStore().getComponent(ref, Player.getComponentType());
        if (player == null) return;
        Set<HudComponent> shown = EnumSet.noneOf(HudComponent.class);
        for (String c : components.split(",")) if (!c.isBlank()) shown.add(HudComponent.valueOf(c.trim()));
        player.getHudManager().setVisibleHudComponents(playerRef, shown);
    }

    static void clearInventory(Store<EntityStore> store, Ref<EntityStore> ref) {
        for (var type : List.of(InventoryComponent.Hotbar.getComponentType(),
                InventoryComponent.Storage.getComponentType(),
                InventoryComponent.Utility.getComponentType(), InventoryComponent.Armor.getComponentType())) {
            InventoryComponent inv = store.getComponent(ref, type);
            if (inv != null) inv.getInventory().clear();
        }
    }

    static boolean give(Store<EntityStore> store, Ref<EntityStore> ref, String item, int count) {
        var inv = InventoryComponent.getCombined(store, ref, InventoryComponent.HOTBAR_FIRST);
        return inv != null && inv.addItemStack(new ItemStack(item, count)).succeeded();
    }

    static void giveReward(Store<EntityStore> store, Ref<EntityStore> ref, String item) {
        InventoryComponent.Armor armor = store.getComponent(ref, InventoryComponent.Armor.getComponentType());
        ItemStack stack = new ItemStack(item, 1);
        if (armor != null && item.startsWith("Armor_") && armor.getInventory().canAddItemStack(stack)) {
            armor.getInventory().addItemStack(stack);
            return;
        }
        give(store, ref, item, 1);
    }

    static boolean matches(ItemStack stack, String globs) {
        return stack != null && !stack.isEmpty() && SensesConfig.matchesAny(stack.getItemId(), globs);
    }

    static void lockMovement(Store<EntityStore> store, Ref<EntityStore> ref, PlayerRef playerRef, boolean lock) {
        MovementManager mm = store.getComponent(ref, MovementManager.getComponentType());
        if (mm == null) return;
        if (lock) {
            MovementSettings s = mm.getSettings();
            s.baseSpeed = 0f;
            s.climbSpeed = 0f;
            s.climbSpeedLateral = 0f;
            s.collisionExpulsionForce = 0f;
        } else {
            mm.applyDefaultSettings();
        }
        mm.update(playerRef.getPacketHandler());
    }
}
