package io.madoka.magic.space;

import com.mojang.blaze3d.systems.RenderSystem;
import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

final class GemSpaceButton extends Button {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            GemSpace.MOD_ID, "textures/gui/gem_space_buttons.png");
    private static final int TILE_SIZE = 30;
    private static final int STATE_STEP = 32;
    private static final int BORDER = 4;
    private static final int TEXT = 0xFFFFD9EB;
    private static final int MUTED_TEXT = 0xFFC9AFD9;

    private final ItemStack icon;
    private final ResourceLocation sprite;
    private final BooleanSupplier selected;

    GemSpaceButton(int x, int y, int width, int height, Component label, OnPress action) {
        this(x, y, width, height, label, action, ItemStack.EMPTY, null, () -> false);
    }

    GemSpaceButton(int x, int y, int width, int height, Component label, OnPress action,
                   ItemStack icon, ResourceLocation sprite, BooleanSupplier selected) {
        super(Button.builder(label, action).bounds(x, y, width, height));
        this.icon = icon;
        this.sprite = sprite;
        this.selected = selected;
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int textureY = 0;
        if (!active) {
            textureY = 2 * STATE_STEP;
        } else if (isHoveredOrFocused() || selected.getAsBoolean()) {
            textureY = STATE_STEP;
        }
        RenderSystem.enableBlend();
        graphics.blitNineSliced(TEXTURE, getX(), getY(), getWidth(), getHeight(),
                BORDER, TILE_SIZE, TILE_SIZE, 0, textureY);
        RenderSystem.disableBlend();

        int iconX = getX() + (getWidth() - 16) / 2;
        int iconY = getY() + (getHeight() - 16) / 2;
        if (!icon.isEmpty()) {
            graphics.renderItem(icon, iconX, iconY);
        } else if (sprite != null) {
            RenderSystem.enableBlend();
            graphics.blit(sprite, iconX, iconY, 0, 0, 16, 16, 16, 16);
            RenderSystem.disableBlend();
        } else {
            renderScrollingString(graphics, Minecraft.getInstance().font, BORDER, active ? TEXT : MUTED_TEXT);
        }
    }
}
