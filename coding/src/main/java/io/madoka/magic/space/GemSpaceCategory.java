package io.madoka.magic.space;

import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ShearsItem;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.item.TridentItem;
import net.minecraftforge.common.ToolActions;

/** 每个物品只归入一个分类，避免在方块分类中混入可食用物品。 */
enum GemSpaceCategory {
    ALL, BLOCKS, EQUIPMENT, FOOD, OTHER;

    boolean matches(ItemStack stack) {
        return this == ALL || classify(stack) == this;
    }

    private static GemSpaceCategory classify(ItemStack stack) {
        var item = stack.getItem();
        if (stack.getFoodProperties(null) != null) return FOOD;
        if (item instanceof TieredItem || item instanceof ArmorItem || item instanceof BowItem
                || item instanceof CrossbowItem || item instanceof ShieldItem || item instanceof TridentItem
                || item instanceof ShearsItem || stack.is(Items.ELYTRA) || stack.is(ItemTags.TRIMMABLE_ARMOR)
                || ToolActions.DEFAULT_FISHING_ROD_ACTIONS.stream().anyMatch(stack::canPerformAction)) {
            return EQUIPMENT;
        }
        return item instanceof BlockItem ? BLOCKS : OTHER;
    }
}
