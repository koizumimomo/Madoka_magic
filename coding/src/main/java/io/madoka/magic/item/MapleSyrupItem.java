package io.madoka.magic.item;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

public final class MapleSyrupItem extends Item {
    public MapleSyrupItem() {
        super(new Item.Properties().stacksTo(16)
                .food(new FoodProperties.Builder().nutrition(3).saturationMod(0.3F).build()));
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.DRINK;
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity user) {
        ItemStack rest = super.finishUsingItem(stack, level, user);
        if (user instanceof Player player && !player.getAbilities().instabuild) {
            ItemStack bottle = new ItemStack(Items.GLASS_BOTTLE);
            if (rest.isEmpty()) return bottle;
            if (!level.isClientSide && !player.addItem(bottle)) player.drop(bottle, false);
        }
        return rest;
    }
}
