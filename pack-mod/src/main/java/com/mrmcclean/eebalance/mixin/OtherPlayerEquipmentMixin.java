package com.mrmcclean.eebalance.mixin;

import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Pack fix: two players on a server crashed each other's game the moment they saw each other. The server tells
 * every client what the other players wear, including the Accessory API's (the Aether's) accessory slots, numbered
 * from 5 up after the held item (0) and armour (1 to 4). StationAPI's equipment packet hands each slot to the other
 * player's equipStack, which knows only 0 to 4, and slot 5 went past the end of the armour array
 * (ArrayIndexOutOfBoundsException, then Beta closed). Accessory slots now go in the player's accessory inventory, as
 * the Accessory API does for Beta's own packet; an unknown slot is ignored.
 */
@Pseudo
@Mixin(targets = "net.modificationstation.stationapi.impl.client.network.StationItemsClientNetworkHandler", remap = false)
public class OtherPlayerEquipmentMixin {
    @Redirect(method = "onEntityEquipmentUpdate", at = @At(value = "INVOKE", target = "Lnet/minecraft/class_57;equipStack(ILnet/minecraft/class_31;)V", remap = false), remap = false, require = 0)
    private void eebalance$equip(Entity entity, int slot, ItemStack stack) {
        try {
            if (slot >= 5) {
                Object inv = entity.getClass().getMethod("getAccessoryInventory").invoke(entity);
                int size = (Integer) inv.getClass().getMethod("method_948").invoke(inv); // Inventory.size
                if (slot - 5 < size) inv.getClass().getMethod("replaceStack", int.class, ItemStack.class).invoke(inv, slot - 5, stack);
                return;
            }
            entity.getClass().getMethod("equipStack", int.class, ItemStack.class).invoke(entity, slot, stack);
        } catch (Throwable ignored) {} // a slot this client doesn't have: nothing to show
    }
}
