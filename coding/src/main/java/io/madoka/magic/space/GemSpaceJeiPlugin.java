package io.madoka.magic.space;

import java.util.List;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.handlers.IGlobalGuiHandler;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandler;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.registration.IRecipeTransferRegistration;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.crafting.CraftingRecipe;

/** JEI 在客户端发现此插件；别在公共注册代码里主动加载它。 */
@JeiPlugin
public final class GemSpaceJeiPlugin implements IModPlugin {
    @Override
    public ResourceLocation getPluginUid() {
        return ResourceLocation.fromNamespaceAndPath(GemSpace.MOD_ID, "gem_space");
    }

    @Override
    public void registerRecipeTransferHandlers(IRecipeTransferRegistration registration) {
        var helper = registration.getTransferHelper();
        registration.addRecipeTransferHandler(new IRecipeTransferHandler<GemSpaceMenu, CraftingRecipe>() {
            @Override public Class<GemSpaceMenu> getContainerClass() { return GemSpaceMenu.class; }
            @Override public Optional<MenuType<GemSpaceMenu>> getMenuType() { return Optional.of(GemSpace.MENU.get()); }
            @Override public RecipeType<CraftingRecipe> getRecipeType() { return RecipeTypes.CRAFTING; }

            @Override
            public IRecipeTransferError transferRecipe(GemSpaceMenu menu, CraftingRecipe recipe, IRecipeSlotsView slots,
                                                       Player player, boolean maxTransfer, boolean doTransfer) {
                String prefix = "gui.madoka_magic.gem_space.craft.";
                if (player.containerMenu != menu || player.isSpectator()) return helper.createInternalError();
                if (!GemSpaceCrafting.supports(recipe)) {
                    return helper.createUserErrorWithTooltip(Component.translatable(prefix + "unsupported"));
                }
                if (doTransfer) {
                    GemSpace.CHANNEL.sendToServer(new GemSpace.CraftStored(menu.containerId, recipe.getId(), menu.craftToStorage(), menu.craftAmount()));
                    return null;
                }
                return new IRecipeTransferError() {
                    @Override public Type getType() { return Type.COSMETIC; }
                    @Override public int getButtonHighlightColor() { return 0; }
                    @Override public void getTooltip(ITooltipBuilder tooltip) {
                        tooltip.add(Component.translatable(prefix + (menu.craftToStorage() ? "jei_storage" : "jei_inventory")));
                        if (!menu.view.recovery()) {
                            var missing = GemSpaceCrafting.missingSummary(recipe, menu.view.entries(), menu.extra);
                            if (missing.isEmpty()) {
                                tooltip.add(Component.translatable(prefix + "materials_ready").withStyle(ChatFormatting.GREEN));
                            } else {
                                tooltip.add(Component.translatable(prefix + "missing_title").withStyle(ChatFormatting.RED));
                                missing.forEach(line -> tooltip.add(line.copy().withStyle(ChatFormatting.RED)));
                                tooltip.add(Component.translatable(prefix + "path_hint").withStyle(ChatFormatting.GRAY));
                            }
                        }
                        tooltip.add(Component.translatable(prefix + "batch_tooltip", menu.craftAmount()));
                    }
                };
            }
        }, RecipeTypes.CRAFTING);
    }

    @Override
    public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        registration.addGlobalGuiHandler(new IGlobalGuiHandler() {
            @Override
            public List<Rect2i> getGuiExtraAreas() {
                var area = GemSpaceClient.collectButtonArea(Minecraft.getInstance().screen);
                return area == null ? List.of() : List.of(area);
            }
        });
    }
}
