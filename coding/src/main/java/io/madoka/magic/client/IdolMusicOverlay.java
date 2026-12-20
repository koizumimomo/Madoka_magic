package io.madoka.magic.client;

import com.mojang.math.Axis;
import io.madoka.magic.MadokaMagic;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** 偶像信息页左下角的主题曲播放器：唱片旋转、播放状态与开关。 */
@Mod.EventBusSubscriber(modid = MadokaMagic.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class IdolMusicOverlay {
    private static final ResourceLocation RECORD =
            ResourceLocation.fromNamespaceAndPath(MadokaMagic.MODID, "textures/gui/idol_record.png");
    private static final int RECORD_SIZE = 28;
    private static final int PLAYER_HEIGHT = 38;
    private static float recordAngle;

    private IdolMusicOverlay() {
    }

    private static int[] bounds(Screen screen) {
        int panelWidth = Math.min(340, screen.width - 16);
        int panelHeight = Math.min(220, screen.height - 12);
        int left = (screen.width - panelWidth) / 2;
        int top = (screen.height - panelHeight) / 2;
        int divider = left + panelWidth * 2 / 5;
        int bottom = top + panelHeight;
        int playerWidth = Math.max(88, Math.min(124, divider - left - 12));
        int x = (left + divider) / 2 - playerWidth / 2;
        int y = bottom - 70;
        return new int[] {x, y, playerWidth, PLAYER_HEIGHT};
    }

    private static boolean isIdolInfoScreen(Screen screen) {
        return screen instanceof MagicalGirlInfoScreen && IdolBgmController.idolPageVisible();
    }

    @SubscribeEvent
    public static void onRenderPost(ScreenEvent.Render.Post event) {
        Screen screen = event.getScreen();
        if (!isIdolInfoScreen(screen)) {
            return;
        }
        GuiGraphics graphics = event.getGuiGraphics();
        Font font = Minecraft.getInstance().font;
        int[] box = bounds(screen);
        int x = box[0], y = box[1], w = box[2], h = box[3];
        int mouseX = event.getMouseX(), mouseY = event.getMouseY();
        boolean hovered = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
        boolean enabled = IdolBgmController.isEnabled();
        boolean playing = IdolBgmController.isPlaying();

        int border = hovered ? 0xFFE56593 : 0xFF5A4A6E;
        graphics.fill(x + 1, y, x + w - 1, y + 1, border);
        graphics.fill(x + 1, y + h - 1, x + w - 1, y + h, border);
        graphics.fill(x, y + 1, x + 1, y + h - 1, border);
        graphics.fill(x + w - 1, y + 1, x + w, y + h - 1, border);
        graphics.fill(x + 1, y + 1, x + w - 1, y + h - 1, hovered ? 0xFF2C2238 : 0xFF241C30);
        graphics.fill(x + 2, y + 1, x + w - 2, y + 2, 0xFF35274A);

        if (playing) {
            recordAngle = (float) ((Util.getMillis() * 0.198D) % 360.0D);
        }
        int discX = x + 5;
        int discY = y + (h - RECORD_SIZE) / 2;
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(discX + RECORD_SIZE / 2.0F, discY + RECORD_SIZE / 2.0F, 0.0F);
        pose.mulPose(Axis.ZP.rotationDegrees(recordAngle));
        pose.translate(-RECORD_SIZE / 2.0F, -RECORD_SIZE / 2.0F, 0.0F);
        if (!enabled) {
            graphics.setColor(1.0F, 1.0F, 1.0F, 0.45F);
        }
        graphics.blit(RECORD, 0, 0, 0.0F, 0.0F, RECORD_SIZE, RECORD_SIZE, RECORD_SIZE, RECORD_SIZE);
        graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
        pose.popPose();

        int textX = x + 37;
        graphics.drawString(font, Component.translatable("screen.madoka_magic.info.idol_bgm.title"), textX, y + 7,
                enabled ? 0xFFFFFF : 0xA99DB8, false);
        String statusKey = !enabled ? "screen.madoka_magic.info.idol_bgm.off"
                : playing ? "screen.madoka_magic.info.idol_bgm.playing"
                : "screen.madoka_magic.info.idol_bgm.paused";
        int statusColor = !enabled ? 0x8F84A0 : playing ? 0xFFD3A8 : 0xB7ACBF;
        graphics.drawString(font, Component.translatable(statusKey), textX, y + 20, statusColor, false);

        int sw = 18, sh = 10;
        int swX = x + w - sw - 7;
        int swY = y + (h - sh) / 2;
        int trackColor = enabled ? 0xFFE56593 : 0xFF5A4A6E;
        graphics.fill(swX + 1, swY, swX + sw - 1, swY + sh, trackColor);
        graphics.fill(swX, swY + 1, swX + sw, swY + sh - 1, trackColor);
        int knobX = enabled ? swX + sw - 8 : swX + 2;
        graphics.fill(knobX, swY + 2, knobX + 6, swY + 8, enabled ? 0xFFFFF2F7 : 0xFFB7ACBF);

        if (hovered) {
            graphics.renderTooltip(font, Component.translatable("screen.madoka_magic.info.idol_bgm.tooltip"),
                    mouseX, mouseY);
        }
    }

    @SubscribeEvent
    public static void onMouseClicked(ScreenEvent.MouseButtonPressed.Pre event) {
        if (event.getButton() != 0 || !isIdolInfoScreen(event.getScreen())) {
            return;
        }
        int[] box = bounds(event.getScreen());
        double mouseX = event.getMouseX(), mouseY = event.getMouseY();
        if (mouseX >= box[0] && mouseX < box[0] + box[2] && mouseY >= box[1] && mouseY < box[1] + box[3]) {
            IdolBgmController.toggleEnabled();
            event.setCanceled(true);
        }
    }
}
