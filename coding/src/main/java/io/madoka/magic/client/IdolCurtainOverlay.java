package io.madoka.magic.client;

import io.madoka.magic.MadokaMagic;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** 偶像「谢幕」的屏幕特效：两片幕布从屏幕中央向两侧拉开，然后淡出。 */
@Mod.EventBusSubscriber(modid = MadokaMagic.MODID, value = Dist.CLIENT)
public final class IdolCurtainOverlay {
    private static final long SLIDE_MS = 850L;
    private static final long FADE_MS = 300L;
    private static long started = -1L;
    private static boolean witch;

    private IdolCurtainOverlay() {
    }

    public static void start(boolean dark) {
        started = Util.getMillis();
        witch = dark;
    }

    public static void reset() {
        started = -1L;
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        started = -1L;
    }

    static void render(ForgeGui gui, GuiGraphics graphics, float partialTick, int width, int height) {
        if (started < 0) {
            return;
        }
        long elapsed = Util.getMillis() - started;
        if (elapsed >= SLIDE_MS + FADE_MS) {
            started = -1L;
            return;
        }
        float open = Mth.clamp(elapsed / (float) SLIDE_MS, 0.0F, 1.0F);
        open = 1.0F - (1.0F - open) * (1.0F - open) * (1.0F - open);
        float fade = 1.0F - Mth.clamp((elapsed - SLIDE_MS) / (float) FADE_MS, 0.0F, 1.0F);
        int alpha = Math.round(255.0F * fade);
        if (alpha <= 0) {
            return;
        }
        int half = width / 2;
        int shift = Math.round(open * half);
        int deep = witch ? 0x1a0d29 : 0x3a182c;
        int mid = witch ? 0x2e1240 : 0x6e2749;
        int light = witch ? 0x4a1c68 : 0xa63a63;
        int accent = witch ? 0xd2b0ff : 0xffd3a8;
        int bright = witch ? 0xf4e6ff : 0xfff2f7;
        drawPanel(graphics, -shift, half - shift, height, deep, mid, light, accent, bright, alpha, true);
        drawPanel(graphics, half + shift, width + shift, height, deep, mid, light, accent, bright, alpha, false);
    }

    private static void drawPanel(GuiGraphics graphics, int x0, int x1, int height, int deep, int mid, int light,
                                  int accent, int bright, int alpha, boolean left) {
        int width = x1 - x0;
        if (width <= 0) {
            return;
        }
        int fold = Math.max(10, width / 14);
        int[] colors = {deep, mid, light, mid};
        for (int x = x0, i = 0; x < x1; x += fold, i++) {
            int end = Math.min(x + fold, x1);
            int color = colors[i % colors.length];
            graphics.fill(x, 0, end, height, withAlpha(color, alpha));
            graphics.fill(x, 0, Math.min(x + 2, end), height, withAlpha(lighten(color, 0.18F), alpha * 3 / 4));
            graphics.fill(Math.max(x, end - 2), 0, end, height, withAlpha(darken(color, 0.25F), alpha));
        }
        int valanceHeight = Math.max(30, height / 7);
        int scallop = Math.max(8, width / 10);
        for (int x = x0; x < x1; x += scallop) {
            int end = Math.min(x + scallop, x1);
            int cx = (x + end) / 2;
            int drop = (int) (Math.abs(Math.sin((cx - x0) * Math.PI / 48.0D)) * 12.0D);
            int bottom = valanceHeight + drop;
            graphics.fill(x, 0, end, bottom, withAlpha(mid, alpha));
            graphics.fill(x, 0, end, Math.min(10, bottom), withAlpha(deep, alpha));
            graphics.fill(x, bottom - 3, end, bottom, withAlpha(accent, alpha));
            graphics.fill(x, bottom - 5, end, bottom - 3, withAlpha(bright, alpha * 2 / 3));
        }
        int edge = left ? x1 - 6 : x0;
        graphics.fill(edge, 0, edge + 6, height, withAlpha(accent, alpha));
        graphics.fill(edge + (left ? 5 : 0), 0, edge + (left ? 6 : 1), height, withAlpha(bright, alpha));
        graphics.fill(x0, height - 8, x1, height, withAlpha(deep, alpha));
        graphics.fill(x0, height - 6, x1, height - 4, withAlpha(accent, alpha));
        int tassel = Math.max(40, height / 10);
        int tasselX = left ? x1 - 12 : x0 + 6;
        for (int y = valanceHeight + 20; y < height - 16; y += tassel) {
            graphics.fill(tasselX, y, tasselX + 6, y + 10, withAlpha(bright, alpha));
            graphics.fill(tasselX + 1, y + 10, tasselX + 5, y + 16, withAlpha(accent, alpha));
        }
    }

    private static int withAlpha(int rgb, int alpha) {
        return (Mth.clamp(alpha, 0, 255) << 24) | (rgb & 0xFFFFFF);
    }

    private static int lighten(int rgb, float amount) {
        int r = (rgb >> 16) & 255;
        int g = (rgb >> 8) & 255;
        int b = rgb & 255;
        r = Math.round(r + (255 - r) * amount);
        g = Math.round(g + (255 - g) * amount);
        b = Math.round(b + (255 - b) * amount);
        return (r << 16) | (g << 8) | b;
    }

    private static int darken(int rgb, float amount) {
        int r = (rgb >> 16) & 255;
        int g = (rgb >> 8) & 255;
        int b = rgb & 255;
        return (Math.round(r * (1.0F - amount)) << 16) | (Math.round(g * (1.0F - amount)) << 8)
                | Math.round(b * (1.0F - amount));
    }
}
