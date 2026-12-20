package io.madoka.magic.client;

import io.madoka.magic.MadokaMagic;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.controls.KeyBindsScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.TextColor;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

/**
 * 原版与 Controlling 在键位冲突时会把按键名硬编码成白色（并用红色括号包住）。
 * 在浅色草莓奶霜按钮上白字不可读，这里在渲染前把冲突按键名的白色替换为深玫色。
 */
@Mod.EventBusSubscriber(modid = MadokaMagic.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class KeybindConflictColor {
    private static final int CONFLICT_KEY_COLOR = 0x78364F;
    private static final int WHITE = 0xFFFFFF;

    private KeybindConflictColor() {
    }

    @SubscribeEvent
    public static void onRenderPre(ScreenEvent.Render.Pre event) {
        Screen screen = event.getScreen();
        if (!(screen instanceof KeyBindsScreen)) {
            return;
        }
        for (GuiEventListener child : screen.children()) {
            if (child instanceof AbstractSelectionList<?> list) {
                for (Object entryObj : list.children()) {
                    if (entryObj instanceof ContainerEventHandler entry) {
                        for (GuiEventListener widget : entry.children()) {
                            if (widget instanceof AbstractButton button) {
                                fixButton(button);
                            }
                        }
                    }
                }
            } else if (child instanceof AbstractButton button) {
                fixButton(button);
            }
        }
    }

    private static void fixButton(AbstractButton button) {
        Component message = button.getMessage();
        if (hasWhite(message)) {
            button.setMessage(recolor(message));
        }
    }

    private static boolean hasWhite(Component component) {
        TextColor color = component.getStyle().getColor();
        if (color != null && color.getValue() == WHITE) {
            return true;
        }
        for (Component sibling : component.getSiblings()) {
            if (hasWhite(sibling)) {
                return true;
            }
        }
        return false;
    }

    private static Component recolor(Component component) {
        MutableComponent copy = component.copy();
        TextColor color = copy.getStyle().getColor();
        if (color != null && color.getValue() == WHITE) {
            copy.withStyle(style -> style.withColor(CONFLICT_KEY_COLOR));
        }
        List<Component> siblings = copy.getSiblings();
        for (int i = 0; i < siblings.size(); i++) {
            Component sibling = siblings.get(i);
            if (hasWhite(sibling)) {
                siblings.set(i, recolor(sibling));
            }
        }
        return copy;
    }
}
