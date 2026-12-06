package io.madoka.magic.space;

import java.util.Comparator;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.inventory.SmithingMenu;
import net.minecraft.world.inventory.StonecutterMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.StonecutterRecipe;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;

public enum GemSpaceStation {
    NONE(null, "none", 0, -1),
    CRAFTING(Items.CRAFTING_TABLE, "crafting", 10, 0),
    ANVIL(Items.ANVIL, "anvil", 3, 2),
    GRINDSTONE(Items.GRINDSTONE, "grindstone", 3, 2),
    SMITHING(Items.SMITHING_TABLE, "smithing", 4, 3),
    STONECUTTER(Items.STONECUTTER, "stonecutter", 2, 1),
    ARCANE_ANVIL(null, "arcane_anvil", 3, 2);

    private static final String IRONS = "irons_spellbooks";
    final Item item;
    final String name;
    final int slots;
    final int result;

    GemSpaceStation(Item item, String name, int slots, int result) {
        this.item = item;
        this.name = name;
        this.slots = slots;
        this.result = result;
    }

    Item icon() {
        if (this == ARCANE_ANVIL && ModList.get().isLoaded(IRONS) && GemSpaceIrons.supported()) {
            Item resolved = ForgeRegistries.ITEMS.getValue(ResourceLocation.fromNamespaceAndPath(IRONS, name));
            if (resolved != null && resolved != Items.AIR) return resolved;
        }
        return item == null ? Items.AIR : item;
    }

    boolean isTool() {
        return this != NONE && this != CRAFTING;
    }

    boolean matches(Item candidate) {
        if (!isTool()) return false;
        Item icon = icon();
        return (icon != Items.AIR && icon == candidate)
                || (this == ANVIL && (candidate == Items.CHIPPED_ANVIL || candidate == Items.DAMAGED_ANVIL));
    }

    boolean available(GemSpaceStore store) {
        return isTool() && store.entries.stream().anyMatch(entry -> matches(entry.item().getItem()));
    }

    // 槽坐标指向 16×16 物品图标，槽边框向外多一像素。
    int localX(int slot) {
        return switch (this) {
            case CRAFTING -> slot == result ? 64 : (slot - 1) % 3 * 18;
            case ANVIL, ARCANE_ANVIL -> slot == result ? 86 : 10 + slot * 30;
            case GRINDSTONE -> slot == result ? 86 : 26;
            case SMITHING -> slot == result ? 90 : 10 + slot * 18;
            case STONECUTTER -> slot == result ? 110 : 8;
            case NONE -> 0;
        };
    }

    int localY(int slot) {
        return switch (this) {
            case CRAFTING -> slot == result ? 18 : (slot - 1) / 3 * 18;
            case ANVIL -> 42;
            case ARCANE_ANVIL, SMITHING -> 30;
            case GRINDSTONE -> slot == result ? 37 : 26 + slot * 22;
            case STONECUTTER -> 42;
            case NONE -> 0;
        };
    }

    int x(int slot) { return 185 + localX(slot); }
    int y(int slot) { return 58 + localY(slot); }

    AbstractContainerMenu create(GemSpaceMenu parent, Inventory inventory) {
        ContainerLevelAccess access = inventory.player.level().isClientSide ? ContainerLevelAccess.NULL
                : ContainerLevelAccess.create(inventory.player.level(), inventory.player.blockPosition());
        return switch (this) {
            case CRAFTING -> new CraftingMenu(parent.containerId, inventory, access) {
                @Override public int incrementStateId() { return parent.incrementStateId(); }
            };
            case ANVIL -> new AnvilMenu(parent.containerId, inventory, ContainerLevelAccess.NULL) {
                @Override public void removed(Player player) {
                    super.removed(player);
                    if (!player.level().isClientSide) clearContainer(player, inputSlots);
                }
            };
            case GRINDSTONE -> new GrindstoneMenu(parent.containerId, inventory, access);
            case SMITHING -> new SmithingMenu(parent.containerId, inventory, access);
            case STONECUTTER -> new StonecutterMenu(parent.containerId, inventory, access) {
                @Override
                public void slotsChanged(Container container) {
                    var previous = getRecipes();
                    super.slotsChanged(container);
                    if (getRecipes() != previous) {
                        // 两端用同一配方顺序，同名产物也按配方 ID 确定次序。
                        getRecipes().sort(Comparator.comparing(StonecutterRecipe::getId));
                    }
                }
            };
            case ARCANE_ANVIL -> ModList.get().isLoaded(IRONS)
                    ? GemSpaceIrons.arcaneAnvil(parent.containerId, inventory, access) : null;
            case NONE -> null;
        };
    }

    ItemStack displayStack() { return icon().getDefaultInstance(); }
}
