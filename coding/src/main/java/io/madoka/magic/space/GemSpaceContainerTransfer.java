package io.madoka.magic.space;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.FurnaceResultSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.SlotItemHandler;
import net.minecraftforge.items.wrapper.InvWrapper;
import net.minecraftforge.items.wrapper.PlayerArmorInvWrapper;
import net.minecraftforge.items.wrapper.PlayerInvWrapper;
import net.minecraftforge.items.wrapper.PlayerMainInvWrapper;
import net.minecraftforge.items.wrapper.PlayerOffhandInvWrapper;

/** 从服务端当前打开的容器收纳实物。 */
final class GemSpaceContainerTransfer {
    private static final String MESSAGE = "gui.madoka_magic.gem_space.container_transfer.";

    private GemSpaceContainerTransfer() {}

    static void collect(ServerPlayer player, int menuId) {
        var menu = player.containerMenu;
        if (!player.isAlive() || player.isSpectator() || menu == player.inventoryMenu
                || menu instanceof GemSpaceMenu || menu.containerId != menuId || !menu.stillValid(player)) return;
        if (!GemSpacePlayerData.isContracted(player)) {
            player.displayClientMessage(Component.translatable("gui.madoka_magic.gem_space.contract"), true);
            return;
        }

        GemSpaceStore store = GemSpaceStore.read(player);
        int capacity = GemSpaceStore.capacity(player);
        long moved = 0;
        boolean full = false;
        boolean returned = false;
        try {
            for (Slot slot : menu.slots) {
                if (player.containerMenu != menu) break;
                if (!slot.isActive() || isPlayerSlot(slot)) continue;
                ItemStack stack = slot.getItem();
                // 熔炉产物已实际存入容器。其余只读槽可能是合成预览或展示槽。
                if (stack.isEmpty() || !slot.mayPickup(player) || !menu.canTakeItemForPickAll(stack, slot)
                        || (!(slot instanceof FurnaceResultSlot) && !slot.mayPlace(stack))) continue;
                if (!store.canInsert(stack, capacity)) {
                    full = true;
                    continue;
                }

                // 某些模组的槽位会限制单次提取数量，按实际取出的数量入账。
                ItemStack removed = slot.remove(stack.getCount());
                if (removed.isEmpty()) continue;
                if (store.insert(removed, capacity)) {
                    moved += removed.getCount();
                    slot.onTake(player, removed);
                } else {
                    // 自定义槽位可能在取出时更改物品。将无法入匣的物品交还玩家。
                    player.getInventory().placeItemBackInInventory(removed);
                    returned = true;
                }
            }
        } finally {
            if (moved > 0) store.save(player);
            if (player.containerMenu == menu) menu.broadcastChanges();
        }

        Component message;
        if (moved > 0) {
            message = Component.translatable(MESSAGE + (full ? "partial" : "moved"), moved);
        } else {
            message = Component.translatable(MESSAGE + (full ? "full" : "empty"));
        }
        if (returned) {
            message = moved > 0 || full
                    ? message.copy().append(" ").append(Component.translatable(MESSAGE + "returned"))
                    : Component.translatable(MESSAGE + "returned");
        }
        player.displayClientMessage(message, true);
    }

    private static boolean isPlayerSlot(Slot slot) {
        if (slot.container instanceof Inventory) return true;
        if (!(slot instanceof SlotItemHandler handlerSlot)) return false;
        var handler = handlerSlot.getItemHandler();
        return handler instanceof PlayerInvWrapper || handler instanceof PlayerMainInvWrapper
                || handler instanceof PlayerArmorInvWrapper || handler instanceof PlayerOffhandInvWrapper
                || (handler instanceof InvWrapper wrapper && wrapper.getInv() instanceof Inventory);
    }
}
