package io.madoka.magic.space;

import java.util.List;
import java.util.Optional;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.handlers.IGlobalGuiHandler;
import mezz.jei.api.gui.handlers.IGuiContainerHandler;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandler;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.registration.IRecipeTransferRegistration;
import mezz.jei.api.runtime.IClickableIngredient;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.SmithingRecipe;
import net.minecraft.world.item.crafting.SmithingTrimRecipe;
import net.minecraftforge.registries.ForgeRegistries;

/** JEI 在客户端发现此插件；别在公共注册代码里主动加载它。 */
@JeiPlugin
public final class GemSpaceJeiPlugin implements IModPlugin {
    @Override
    public ResourceLocation getPluginUid() {
        return ResourceLocation.fromNamespaceAndPath(GemSpace.MOD_ID, "gem_space");
    }

    @Override
    public void registerRecipeTransferHandlers(IRecipeTransferRegistration registration) {
        registerTransfer(registration, RecipeTypes.CRAFTING);
        registerTransfer(registration, RecipeTypes.SMITHING);
    }

    private static <R extends Recipe<?>> void registerTransfer(IRecipeTransferRegistration registration, RecipeType<R> type) {
        var helper = registration.getTransferHelper();
        registration.addRecipeTransferHandler(new IRecipeTransferHandler<GemSpaceMenu, R>() {
            @Override public Class<GemSpaceMenu> getContainerClass() { return GemSpaceMenu.class; }
            @Override public Optional<MenuType<GemSpaceMenu>> getMenuType() { return Optional.of(GemSpace.MENU.get()); }
            @Override public RecipeType<R> getRecipeType() { return type; }

            @Override
            public IRecipeTransferError transferRecipe(GemSpaceMenu menu, R recipe, IRecipeSlotsView slots,
                                                       Player player, boolean maxTransfer, boolean doTransfer) {
                if (player.containerMenu != menu || player.isSpectator()) return helper.createInternalError();
                if (!GemSpaceCrafting.supports(recipe)) {
                    return helper.createUserErrorWithTooltip(GemSpaceCraftPreview.text("unsupported"));
                }
                boolean smithing = recipe instanceof SmithingRecipe;
                if (doTransfer) {
                    ItemStack icon = slots.getSlotViews(RecipeIngredientRole.OUTPUT).stream()
                            .map(IRecipeSlotView::getDisplayedItemStack).flatMap(Optional::stream)
                            .findFirst().orElseGet(() -> recipe.getResultItem(player.level().registryAccess()));
                    ResourceLocation base = null;
                    ResourceLocation addition = null;
                    if (recipe instanceof SmithingTrimRecipe && !icon.isEmpty()) {
                        base = ForgeRegistries.ITEMS.getKey(icon.getItem());
                        var inputs = slots.getSlotViews(RecipeIngredientRole.INPUT);
                        if (inputs.size() == 3) {
                            addition = inputs.get(2).getDisplayedItemStack()
                                    .map(stack -> ForgeRegistries.ITEMS.getKey(stack.getItem())).orElse(null);
                        }
                    }
                    return GemSpaceClient.openCraft(menu, recipe.getId(), icon, smithing, base, addition)
                            ? null : helper.createInternalError();
                }
                return new IRecipeTransferError() {
                    @Override public Type getType() { return Type.COSMETIC; }
                    @Override public int getButtonHighlightColor() { return 0; }
                    @Override public void getTooltip(ITooltipBuilder tooltip) {
                        tooltip.add(GemSpaceCraftPreview.text("chain.jei"));
                        if (smithing && (menu.view.stations() & (1 << GemSpaceStation.SMITHING.ordinal())) == 0) {
                            tooltip.add(GemSpaceCraftPreview.text("smithing_required").copy().withStyle(ChatFormatting.RED));
                        } else if (recipe instanceof CraftingRecipe crafting && !menu.view.recovery()) {
                            var missing = GemSpaceCrafting.missingSummary(crafting, menu.view.entries(), menu.extra);
                            if (!missing.isEmpty()) {
                                tooltip.add(GemSpaceCraftPreview.text("missing_title").copy().withStyle(ChatFormatting.GRAY));
                                missing.forEach(tooltip::add);
                            }
                        }
                    }
                };
            }
        }, type);
    }

    @Override
    public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        var ingredients = registration.getJeiHelpers().getIngredientManager();
        registration.addGuiContainerHandler(GemSpaceScreen.class, new IGuiContainerHandler<GemSpaceScreen>() {
            @Override
            public Optional<IClickableIngredient<?>> getClickableIngredientUnderMouse(
                    GemSpaceScreen screen, double mouseX, double mouseY) {
                var hover = screen.storageHoverAt(mouseX, mouseY);
                if (hover == null) return Optional.empty();
                return ingredients.<ItemStack>createClickableIngredient(
                        VanillaTypes.ITEM_STACK, hover.stack().copy(), hover.area(), false)
                        .map(ingredient -> ingredient);
            }
        });
        registration.addGlobalGuiHandler(new IGlobalGuiHandler() {
            @Override
            public List<Rect2i> getGuiExtraAreas() {
                var area = GemSpaceClient.collectButtonArea(Minecraft.getInstance().screen);
                return area == null ? List.of() : List.of(area);
            }
        });
    }
}
