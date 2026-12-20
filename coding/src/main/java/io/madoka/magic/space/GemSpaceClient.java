package io.madoka.magic.space;

import com.mojang.blaze3d.platform.InputConstants;
import java.lang.ref.WeakReference;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import org.lwjgl.glfw.GLFW;

@Mod.EventBusSubscriber(modid = GemSpace.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class GemSpaceClient {
    // G 键已用于半魔女化，保留原工程的 B 键。
    private static final KeyMapping OPEN = new KeyMapping("key.madoka_magic.open_gem_space",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B, "key.categories.madoka_magic");

    private static final KeyMapping COLLECT_CONTAINER = new KeyMapping("key.madoka_magic.collect_gem_space",
            KeyConflictContext.GUI, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, "key.categories.madoka_magic");

    private static WeakReference<GemSpaceScreen> lastLocket = new WeakReference<>(null);
    private static GemSpaceCraftScreen queuedCraft;
    private static int craftTicket;

    private GemSpaceClient() {}

    static int nextCraftTicket() { return ++craftTicket; }

    static boolean openCraft(GemSpaceMenu menu, ResourceLocation recipe, ItemStack icon, boolean smithing,
                             ResourceLocation trimBase, ResourceLocation trimAddition) {
        Minecraft client = Minecraft.getInstance();
        GemSpaceScreen parent = client.screen instanceof GemSpaceScreen screen ? screen : lastLocket.get();
        if (parent == null || parent.getMenu() != menu || client.player == null || client.player.containerMenu != menu) return false;
        // JEI 会在 transferRecipe 返回之后恢复原容器画面。在下一客户端刻打开预览。
        queuedCraft = new GemSpaceCraftScreen(parent, recipe, icon.copy(), smithing, trimBase, trimAddition);
        return true;
    }

    static void apply(GemSpaceCraftPreview.View message) {
        if (Minecraft.getInstance().screen instanceof GemSpaceCraftScreen screen) screen.apply(message);
    }

    @SubscribeEvent
    public static void registerKeys(RegisterKeyMappingsEvent event) {
        event.register(OPEN);
        event.register(COLLECT_CONTAINER);
    }

    @SubscribeEvent
    public static void registerScreen(FMLClientSetupEvent event) {
        event.enqueueWork(() -> MenuScreens.register(GemSpace.MENU.get(), GemSpaceScreen::new));
    }

    static void apply(GemSpace.Snapshot message) {
        var player = Minecraft.getInstance().player;
        if (player != null && player.containerMenu instanceof GemSpaceMenu menu && menu.containerId == message.menuId()) {
            var view = message.view();
            if (message.offset() == 0) {
                menu.pendingEntries.clear();
                menu.pendingRevision = view.revision();
            }
            if (menu.pendingRevision != view.revision() || menu.pendingEntries.size() != message.offset()) return;
            menu.pendingEntries.addAll(view.entries());
            if (message.complete()) {
                menu.view = new GemSpaceMenu.View(view.revision(), view.recovery(), view.count(), view.capacity(),
                        view.recoveredCount(), view.stations(), List.copyOf(menu.pendingEntries));
                menu.pendingEntries.clear();
            }
        }
    }

    static void apply(GemSpace.CraftFeedback message) {
        var player = Minecraft.getInstance().player;
        if (player != null && player.containerMenu instanceof GemSpaceMenu menu && menu.containerId == message.menuId()) {
            menu.craftFeedback = message.text();
            menu.craftFeedbackUntil = Util.getMillis() + 4000;
            if (Minecraft.getInstance().screen instanceof GemSpaceCraftScreen screen) screen.finish(message);
        }
    }

    private static Component collectLabel() {
        return COLLECT_CONTAINER.isUnbound() ? Component.translatable("gui.madoka_magic.gem_space.collect")
                : Component.translatable("gui.madoka_magic.gem_space.collect_key", COLLECT_CONTAINER.getTranslatedKeyMessage());
    }

    static Rect2i collectButtonArea(Screen screen) {
        if (!(screen instanceof AbstractContainerScreen<?> container)) return null;
        var menu = container.getMenu();
        if (!(menu instanceof ChestMenu) && !(menu instanceof ShulkerBoxMenu)) return null;
        int w = Math.min(container.getXSize(), Math.max(112, Minecraft.getInstance().font.width(collectLabel()) + 14));
        int x = container.getGuiLeft() + (container.getXSize() - w) / 2;
        int y = container.getGuiTop() + container.getYSize() + 3;
        if (y + 18 > screen.height) {
            // 大箱子在高 GUI 缩放下先贴底缩成一条，不遮挡快捷栏。
            int bottom = container.getGuiTop() + container.getYSize();
            int available = screen.height - bottom;
            if (available >= 9) return new Rect2i(x, bottom, w, Math.min(18, available));
            int right = container.getGuiLeft() + container.getXSize() + 3;
            int left = container.getGuiLeft() - w - 3;
            if (right + w <= screen.width) x = right;
            else if (left >= 0) x = left;
            else if (container.getGuiTop() >= 9) {
                int h = Math.min(18, container.getGuiTop());
                return new Rect2i(x, container.getGuiTop() - h, w, h);
            } else return null;
            y = screen.height - 18;
        }
        return new Rect2i(x, y, w, 18);
    }

    @Mod.EventBusSubscriber(modid = GemSpace.MOD_ID, value = Dist.CLIENT)
    public static final class InputEvents {
        private static WeakReference<Screen> suppressRelease = new WeakReference<>(null);
        private static int suppressButton;

        @SubscribeEvent
        public static void addCollectButton(ScreenEvent.Init.Post event) {
            if (event.getScreen() instanceof GemSpaceScreen locket) lastLocket = new WeakReference<>(locket);
            var area = collectButtonArea(event.getScreen());
            if (area == null || !(event.getScreen() instanceof AbstractContainerScreen<?> screen)) return;
            var button = new Button(area.getX(), area.getY(), area.getWidth(), area.getHeight(), collectLabel(),
                    widget -> requestCollect(screen.getMenu()), narration -> narration.get()) {
                @Override
                public boolean mouseClicked(double x, double y, int button) {
                    if (!super.mouseClicked(x, y, button)) return false;
                    // 不让容器把按钮外的鼠标松开当作丢弃手持物。
                    suppressRelease = new WeakReference<>(screen);
                    suppressButton = button;
                    return true;
                }
            };
            button.setTooltip(Tooltip.create(Component.translatable("gui.madoka_magic.gem_space.collect_tooltip")));
            event.addListener(button);
        }
        @SubscribeEvent
        public static void keyPressed(InputEvent.Key event) {
            if (event.getAction() == GLFW.GLFW_PRESS) {
                collectFromScreen(Minecraft.getInstance().screen,
                        InputConstants.getKey(event.getKey(), event.getScanCode()));
            }
        }

        @SubscribeEvent
        public static void mousePressed(ScreenEvent.MouseButtonPressed.Pre event) {
            if (suppressButton == event.getButton()) suppressRelease.clear();
            if (collectFromScreen(event.getScreen(), InputConstants.Type.MOUSE.getOrCreate(event.getButton()))) {
                suppressRelease = new WeakReference<>(event.getScreen());
                suppressButton = event.getButton();
                event.setCanceled(true);
            }
        }

        @SubscribeEvent
        public static void mouseReleased(ScreenEvent.MouseButtonReleased.Pre event) {
            if (event.getScreen() == suppressRelease.get() && event.getButton() == suppressButton) {
                suppressRelease.clear();
                if (event.getScreen() instanceof AbstractContainerScreen<?> container) container.setDragging(false);
                event.setCanceled(true);
            }
        }

        private static boolean collectFromScreen(Screen screen, InputConstants.Key key) {
            var player = Minecraft.getInstance().player;
            if (player == null || player.isSpectator() || !(screen instanceof AbstractContainerScreen<?> container)
                    || !COLLECT_CONTAINER.isActiveAndMatches(key)) return false;
            var menu = container.getMenu();
            if (menu != player.containerMenu || menu == player.inventoryMenu || menu instanceof GemSpaceMenu) return false;

            // 搜索、改名等文本框使用按键时，保留输入行为。
            var focused = screen.getFocused();
            while (focused instanceof ContainerEventHandler parent) focused = parent.getFocused();
            if (focused instanceof EditBox field && field.canConsumeInput()) return false;

            return requestCollect(menu);
        }

        private static boolean requestCollect(AbstractContainerMenu menu) {
            var player = Minecraft.getInstance().player;
            if (player == null || player.isSpectator() || player.containerMenu != menu || menu == player.inventoryMenu
                    || menu instanceof GemSpaceMenu) return false;
            GemSpace.CHANNEL.sendToServer(new GemSpace.CollectContainer(menu.containerId));
            return true;
        }

        @SubscribeEvent
        public static void tick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END) return;
            boolean pressed = false;
            while (OPEN.consumeClick()) pressed = true;
            Minecraft client = Minecraft.getInstance();
            if (queuedCraft != null) {
                var next = queuedCraft;
                queuedCraft = null;
                if (next.menuOpen(client) && client.screen == next.parent()) client.setScreen(next);
            }
            if (pressed && client.player != null && client.screen == null) {
                GemSpace.CHANNEL.sendToServer(new GemSpace.Open());
            }
        }
    }
}
