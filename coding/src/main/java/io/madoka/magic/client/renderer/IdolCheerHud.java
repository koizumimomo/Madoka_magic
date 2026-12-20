package io.madoka.magic.client.renderer;

import io.madoka.magic.MadokaMagic;
import io.madoka.magic.client.ClientIdolState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** 偶像“喝彩”资源条：图标、数值与进度条。 */
public final class IdolCheerHud {
    public static final int WIDTH = 119;
    public static final int HEIGHT = 23;
    private static final ResourceLocation ICON = ResourceLocation.fromNamespaceAndPath(MadokaMagic.MODID,
            "textures/gui/spells/idol_cheer.png");

    private IdolCheerHud() {
    }

    public static void render(GuiGraphics graphics, int x, int y, boolean preview) {
        int cheer = preview ? 60 : ClientIdolState.cheer();
        int max = Math.max(1, preview ? 100 : ClientIdolState.max());
        float gain = preview ? 1.0F : ClientIdolState.gainAge();
        float spent = preview ? 1.0F : ClientIdolState.spentAge();
        var font = Minecraft.getInstance().font;
        graphics.fill(x, y, x + WIDTH, y + HEIGHT, 0xcc1b1724);
        graphics.fill(x, y, x + WIDTH, y + 1, 0xaaa63a63);
        graphics.fill(x, y + HEIGHT - 1, x + WIDTH, y + HEIGHT, 0xaaa63a63);
        graphics.blit(ICON, x + 2, y + 2, 19, 19, 0, 0, 32, 32, 32, 32);
        Component label = Component.translatable("hud.madoka_magic.idol_cheer");
        graphics.drawString(font, label, x + 25, y + 3, 0xffffa3c2, false);
        String counter = cheer + "/" + max;
        int counterColor = gain < 0.25F || spent < 0.3F ? 0xfffff2f7 : 0xfff3dbe6;
        graphics.drawString(font, counter, x + WIDTH - 3 - font.width(counter), y + 3, counterColor, false);
        int barLeft = x + 25;
        int barRight = x + WIDTH - 3;
        graphics.fill(barLeft, y + 17, barRight, y + 20, 0xff3a182c);
        int filled = Math.round((barRight - barLeft) * Math.min(1.0F, cheer / (float) max));
        if (filled > 0) {
            int color = gain < 0.25F ? 0xfffff2f7 : spent < 0.3F ? 0xffd98aa8 : 0xffe56593;
            graphics.fill(barLeft, y + 17, barLeft + filled, y + 20, color);
        }
    }
}
