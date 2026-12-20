package io.madoka.magic.space;

import com.mojang.blaze3d.systems.RenderSystem;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;
import org.lwjgl.glfw.GLFW;

final class GemSpaceScreen extends AbstractContainerScreen<GemSpaceMenu> {
    private static final ResourceLocation BACKGROUND = ResourceLocation.fromNamespaceAndPath(
            GemSpace.MOD_ID, "textures/gui/gem_space.png");
    private static final ResourceLocation FEED_ICON = ResourceLocation.fromNamespaceAndPath(
            GemSpace.MOD_ID, "textures/gui/gem_space_feed.png");
    private static final int EDGE = 0xFFBE89AF;
    private static final int SLOT_EDGE = 0xFF6B4E6B;
    private static final int SLOT_FILL = 0xFF21192C;
    private static final int SLOT_SHADOW = 0xFF1A1324;
    private static final int TEXT = 0xFFFFD9EB;
    private static final int MUTED = 0xFFC9AFD9;
    private static final int GRID_X = 7;
    private static final int GRID_Y = 44;
    private static final int CELL_SIZE = 18;
    private static final int COLUMNS = 9;
    private static final int ROWS = 5;
    private static final int TRACK_X = GRID_X + COLUMNS * CELL_SIZE + 2;
    private static final int TRACK_WIDTH = 7;
    private static final int TRACK_HEIGHT = ROWS * CELL_SIZE;
    private static final int SIDEBAR_X = 182;
    private static final int SIDEBAR_WIDTH = 87;
    private static final int DOCK_X = -25;
    private static final int DOCK_Y = 28;
    private static final int DOCK_STEP = 24;
    private static final int PANEL_TITLE = 12;
    private static final int PANEL_PAD = 6;
    private static final int PANEL_GAP = 7;
    private int stoneRow;
    private boolean draggingStoneTrack;
    private ItemStack stoneInput = ItemStack.EMPTY;
    private static final int FEED_WIDTH = 150;
    private static final int FEED_HEIGHT = 132;

    private final Button[] dockButtons = new Button[GemSpaceStation.values().length];
    private final Button[] feedButtons = new Button[7];
    private Button recovery;
    private Button deposit;
    private Button craftSettings;
    private Button destination;
    private boolean craftSettingsOpen;
    private Button feeding;
    private EditBox search;
    private EditBox rename;
    private ItemStack renameInput = ItemStack.EMPTY;
    private boolean updatingName;

    private String query = "";
    private GemSpaceCategory category = GemSpaceCategory.ALL;
    private GemSpaceMenu.View displayedView;
    private int[] matches = new int[0];
    private int scrollRow;
    private double dragOffset;
    private boolean draggingScrollbar;

    private int panelX = SIDEBAR_X + 6;
    private int panelY = 26;
    private boolean panelMoved;
    private boolean draggingPanel;
    private double panelGrabX;
    private double panelGrabY;

    private int feedX = -FEED_WIDTH - 6;
    private int feedY = 24;
    private boolean feedOpen;
    private boolean feedMoved;
    private boolean draggingFeed;
    private double feedGrabX;
    private double feedGrabY;

    GemSpaceScreen(GemSpaceMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = GemSpaceMenu.WIDTH;
        imageHeight = GemSpaceMenu.HEIGHT;
    }

    private static net.minecraft.network.chat.MutableComponent text(String key, Object... args) {
        return Component.translatable("gui.madoka_magic.gem_space." + key, args);
    }

    private static Component onOff(boolean value) {
        return Component.translatable(value ? "gui.madoka_magic.gem_space.feed.on" : "gui.madoka_magic.gem_space.feed.off");
    }

    @Override
    protected void init() {
        super.init();
        draggingScrollbar = false;
        draggingPanel = false;
        draggingFeed = false;
        int minLeft = Math.min(-DOCK_X, Math.max(0, width - imageWidth));
        if (menu.extraMenu != null && width >= minLeft + imageWidth + PANEL_GAP + panelWidth()) {
            leftPos = Math.max(minLeft, (width - imageWidth - PANEL_GAP - panelWidth()) / 2);
        } else {
            leftPos = Math.max(leftPos, minLeft);
        }
        topPos = Math.max(Math.min(22, Math.max(0, height - imageHeight)), topPos);
        draggingStoneTrack = false;
        search = new EditBox(font, leftPos + GRID_X, topPos + 23, 98, 16, text("search"));
        search.setMaxLength(80);
        search.setHint(text("search"));
        search.setValue(query);
        search.setResponder(value -> {
            query = value;
            scrollRow = 0;
            rebuildMatches();
        });
        addRenderableWidget(search);
        addRenderableWidget(CycleButton.<GemSpaceCategory>builder(value ->
                        text("category." + value.name().toLowerCase(Locale.ROOT)))
                .withValues(GemSpaceCategory.values()).withInitialValue(category).displayOnlyValue()
                .create(leftPos + 108, topPos + 22, 61, 18, text("category"), (button, value) -> {
                    category = value;
                    scrollRow = 0;
                    rebuildMatches();
                }));
        if (net.minecraftforge.fml.ModList.get().isLoaded("jei")) {
            // 与喂食页签并排，避开右上角可能由其他模组加上的整理按钮。
            boolean hasTabRoom = topPos >= 22;
            craftSettings = addRenderableWidget(new GemSpaceButton(leftPos + imageWidth - 78,
                    hasTabRoom ? topPos - 22 : topPos + 17, 54, hasTabRoom ? 20 : 12, text("craft.settings"), button -> {
                        craftSettingsOpen = !craftSettingsOpen;
                        updateCraftSettings();
                    }, ItemStack.EMPTY, null, () -> craftSettingsOpen));
            craftSettings.setTooltip(Tooltip.create(text("craft.hint")));
            // 此处只保留默认去向；数量在每次的合成链窗口里输入。
            destination = themedButton(SIDEBAR_X, 116, SIDEBAR_WIDTH, 17, craftDestination(), button -> {
                menu.craftToStorage = !menu.craftToStorage;
                updateCraftSettings();
            }, ItemStack.EMPTY, null, false);
            destination.setTooltip(Tooltip.create(text("craft.hint")));
            updateCraftSettings();
        }
        recovery = themedButton(SIDEBAR_X, 161, SIDEBAR_WIDTH, 18, text("recovery_count", 0),
                button -> send(GemSpaceMenu.RECOVERY, 0), ItemStack.EMPTY, null, false);
        deposit = themedButton(SIDEBAR_X, 139, SIDEBAR_WIDTH, 18, text("deposit"),
                button -> send(GemSpaceMenu.DEPOSIT, 0), ItemStack.EMPTY, null, false);
        // 喂食入口挂在晶匣边框右上角的外面。
        feeding = addRenderableWidget(new GemSpaceButton(leftPos + imageWidth - 20, topPos - 22, 20, 20,
                text("feeding"), button -> setFeedOpen(!feedOpen), ItemStack.EMPTY, FEED_ICON, () -> feedOpen));
        feeding.setTooltip(Tooltip.create(text("feeding")));

        for (GemSpaceStation station : GemSpaceStation.values()) {
            if (!station.isTool()) continue;
            int index = station.ordinal();
            boolean selected = station == menu.extra;
            Component label = station.icon().getDescription();
            Button button = addRenderableWidget(new GemSpaceButton(leftPos + DOCK_X, topPos + DOCK_Y, 23, 22,
                    label, widget -> send(GemSpaceMenu.STATION + index, 0), station.displayStack(), null,
                    () -> station == menu.extra));
            button.setTooltip(Tooltip.create(selected ? text("close_station", label) : label));
            dockButtons[index] = button;
        }

        rename = null;
        renameInput = ItemStack.EMPTY;
        if (menu.extraMenu instanceof AnvilMenu) {
            rename = new EditBox(font, 0, 0, 90, 10, text("rename"));
            rename.setHint(text("rename"));
            rename.setBordered(false);
            rename.setTextColor(TEXT);
            rename.setMaxLength(50);
            rename.setResponder(name -> {
                if (!updatingName) GemSpace.CHANNEL.sendToServer(new GemSpace.Rename(menu.containerId, name));
            });
            addWidget(rename);
        }

        createFeedButtons();
        if (!panelMoved) {
            panelX = width - leftPos - imageWidth >= panelWidth() + PANEL_GAP
                    ? imageWidth + PANEL_GAP : (leftPos + DOCK_X >= panelWidth() + PANEL_GAP
                    ? DOCK_X - panelWidth() - PANEL_GAP : imageWidth + PANEL_GAP);
            panelY = 26;
        }
        if (!feedMoved) {
            feedX = -FEED_WIDTH - 6;
            feedY = 24;
        }
        clampPanel();
        clampFeed();
        applyPanelLayout();
        applyFeedLayout();
        updateControls();
    }

    // ------------------------------------------------------------ 工作台浮窗（第二个工作台）

    private int panelWidth() { return GemSpaceToolPanel.WIDTH; }

    private int panelHeight() { return GemSpaceToolPanel.HEIGHT; }

    private boolean extraVisible() {
        return menu.extraMenu != null && !feedOpen;
    }

    private void applyPanelLayout() {
        if (rename != null) {
            rename.setX(leftPos + panelX + 11);
            rename.setY(topPos + panelY + 24);
        }
    }

    private void clampPanel() {
        if (menu.extra == GemSpaceStation.NONE) return;
        int absX = Math.max(6, Math.min(width - panelWidth() - 6, leftPos + panelX));
        int absY = Math.max(6, Math.min(height - panelHeight() - 6, topPos + panelY));
        panelX = absX - leftPos;
        panelY = absY - topPos;
    }

    private boolean overPanel(double mouseX, double mouseY) {
        if (!extraVisible()) return false;
        int x = leftPos + panelX;
        int y = topPos + panelY;
        return mouseX >= x && mouseX < x + panelWidth() && mouseY >= y && mouseY < y + panelHeight();
    }

    private int extraSlotAt(double mouseX, double mouseY) {
        if (!overPanel(mouseX, mouseY)) return -1;
        int originX = leftPos + panelX;
        int originY = topPos + panelY;
        for (int i = 0; i < menu.extraSlots; i++) {
            int x = originX + menu.extra.localX(i);
            int y = originY + menu.extra.localY(i);
            if (mouseX >= x && mouseX < x + CELL_SIZE && mouseY >= y && mouseY < y + CELL_SIZE) return i;
        }
        return -1;
    }

    /** 主工作台在工作区里的格子，坐标就是菜单里给的那套。 */
    private int primarySlotAt(double mouseX, double mouseY) {
        if (overPanel(mouseX, mouseY) || overFeed(mouseX, mouseY)) return -1;
        for (int i = 0; i < menu.stationSlots; i++) {
            int x = leftPos + menu.station.x(i);
            int y = topPos + menu.station.y(i);
            if (mouseX >= x && mouseX < x + CELL_SIZE && mouseY >= y && mouseY < y + CELL_SIZE) return i;
        }
        return -1;
    }

    private boolean overRename(double mouseX, double mouseY) {
        return rename != null && rename.visible
                && mouseX >= rename.getX() && mouseX < rename.getX() + rename.getWidth()
                && mouseY >= rename.getY() && mouseY < rename.getY() + rename.getHeight();
    }

    // ------------------------------------------------------------ 喂食浮窗

    private void createFeedButtons() {
        int[] actions = {GemSpaceMenu.BUTTON_ENABLED, GemSpaceMenu.BUTTON_THRESHOLD, GemSpaceMenu.BUTTON_MODE,
                GemSpaceMenu.BUTTON_PRIORITY, GemSpaceMenu.BUTTON_HALF_WITCH, GemSpaceMenu.BUTTON_ATTRACT,
                GemSpaceMenu.BUTTON_TAINT};
        for (int i = 0; i < actions.length; i++) {
            int action = actions[i];
            feedButtons[i] = new GemSpaceButton(0, 0, 68, 16, Component.empty(),
                    button -> clickFeedButton(action), ItemStack.EMPTY, null, () -> false);
        }
    }

    private void clickFeedButton(int id) {
        if (minecraft != null && minecraft.gameMode != null) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
        }
    }

    private void setFeedOpen(boolean open) {
        feedOpen = open;
        setFocused(null);
        draggingFeed = false;
        applyFeedLayout();
        updateControls();
    }

    private void applyFeedLayout() {
        for (int i = 0; i < feedButtons.length; i++) {
            feedButtons[i].setX(leftPos + feedX + PANEL_PAD + (i % 2) * 74);
            feedButtons[i].setY(topPos + feedY + 60 + (i / 2) * 18);
        }
    }

    private void clampFeed() {
        int absX = Math.max(6, Math.min(width - FEED_WIDTH - 6, leftPos + feedX));
        int absY = Math.max(6, Math.min(height - FEED_HEIGHT - 6, topPos + feedY));
        feedX = absX - leftPos;
        feedY = absY - topPos;
    }

    private boolean overFeed(double mouseX, double mouseY) {
        if (!feedOpen) return false;
        int x = leftPos + feedX;
        int y = topPos + feedY;
        return mouseX >= x && mouseX < x + FEED_WIDTH && mouseY >= y && mouseY < y + FEED_HEIGHT;
    }

    private int feedSlotAt(double mouseX, double mouseY) {
        if (!feedOpen) return -1;
        int originX = leftPos + feedX + PANEL_PAD;
        int originY = topPos + feedY + 18;
        for (int i = 0; i < GemSpaceFeed.WHITELIST_SIZE; i++) {
            int x = originX + (i % 4) * CELL_SIZE;
            int y = originY + (i / 4) * CELL_SIZE;
            if (mouseX >= x && mouseX < x + CELL_SIZE && mouseY >= y && mouseY < y + CELL_SIZE) return i;
        }
        return -1;
    }

    private void updateFeedLabels() {
        boolean enabled = menu.feedValue(GemSpaceMenu.DATA_ENABLED) != 0;
        var mode = GemSpaceFeed.Mode.values()[Math.floorMod(menu.feedValue(GemSpaceMenu.DATA_MODE), GemSpaceFeed.Mode.values().length)];
        var priority = GemSpaceFeed.Priority.values()[Math.floorMod(menu.feedValue(GemSpaceMenu.DATA_PRIORITY), GemSpaceFeed.Priority.values().length)];
        var taint = GemSpaceFeed.Taint.values()[Math.floorMod(menu.feedValue(GemSpaceMenu.DATA_TAINT), GemSpaceFeed.Taint.values().length)];
        feedButtons[0].setMessage(text("feed.enabled", onOff(enabled)));
        feedButtons[1].setMessage(text("feed.threshold", GemSpaceFeed.thresholdAt(menu.feedValue(GemSpaceMenu.DATA_THRESHOLD))));
        feedButtons[2].setMessage(text("feed.mode." + mode.name().toLowerCase(Locale.ROOT)));
        feedButtons[3].setMessage(text("feed.priority." + priority.name().toLowerCase(Locale.ROOT)));
        feedButtons[4].setMessage(text("feed.halfwitch", onOff(menu.feedValue(GemSpaceMenu.DATA_HALF_WITCH) != 0)));
        feedButtons[5].setMessage(text("feed.attract", onOff(menu.feedValue(GemSpaceMenu.DATA_ATTRACT) != 0)));
        feedButtons[6].setMessage(text("feed.taint." + taint.name().toLowerCase(Locale.ROOT)));
    }

    // ------------------------------------------------------------ 控件

    @Override
    protected void containerTick() {
        super.containerTick();
        search.tick();
        if (rename != null) rename.tick();
    }

    private Button themedButton(int x, int y, int width, int height, Component label, Button.OnPress action,
                                ItemStack icon, ResourceLocation sprite, boolean selected) {
        return addRenderableWidget(new GemSpaceButton(leftPos + x, topPos + y, width, height, label, action,
                icon, sprite, () -> selected));
    }

    private static void drawFrame(GuiGraphics graphics, int x, int y, int width, int height, int edge, int fill) {
        int right = x + width;
        int bottom = y + height;
        graphics.fill(x, y + 1, right, bottom - 1, edge);
        graphics.fill(x + 1, y, right - 1, bottom, edge);
        graphics.fill(x + 1, y + 1, right - 1, bottom - 1, SLOT_SHADOW);
        graphics.fill(x + 2, y + 2, right - 2, bottom - 2, fill);
    }

    private void updateControls() {
        refreshView();
        menu.hideStationSlots = true;
        menu.hideFeedSlots = true;
        recovery.active = displayedView.revision() != 0;
        recovery.setMessage(displayedView.recovery() ? text("storage") : text("recovery_count", displayedView.recoveredCount()));
        deposit.active = displayedView.revision() != 0;
        int y = topPos + DOCK_Y;
        for (GemSpaceStation station : GemSpaceStation.values()) {
            if (!station.isTool()) continue;
            Button button = dockButtons[station.ordinal()];
            if (button == null) continue;
            boolean available = (displayedView.stations() & (1 << station.ordinal())) != 0;
            button.visible = available && station != menu.station;
            button.active = !feedOpen && menu.getCarried().isEmpty();
            if (button.visible) {
                button.setY(y);
                y += DOCK_STEP;
            }
        }
        for (Button button : feedButtons) {
            if (button != null) button.visible = feedOpen;
        }
        if (feedOpen) updateFeedLabels();
        if (menu.extraMenu instanceof net.minecraft.world.inventory.StonecutterMenu) {
            ItemStack input = menu.getSlot(menu.stationSlots).getItem();
            if (!GemSpaceStore.same(stoneInput, input)) {
                stoneInput = input.copy();
                stoneRow = 0;
            }
            stoneRow = Math.min(stoneRow, stoneMaxRow());
        }
        if (rename != null) {
            rename.visible = extraVisible();
            ItemStack input = menu.getSlot(menu.stationSlots).getItem();
            rename.setEditable(!input.isEmpty());
            if (!GemSpaceStore.same(renameInput, input)) {
                renameInput = input.copy();
                updatingName = true;
                rename.setValue(input.isEmpty() ? "" : input.getHoverName().getString());
                updatingName = false;
            }
        }
    }

    private void refreshView() {
        if (displayedView == menu.view) return;
        if (displayedView != null && displayedView.recovery() != menu.view.recovery() && displayedView.revision() != 0) {
            scrollRow = 0;
            draggingScrollbar = false;
        }
        displayedView = menu.view;
        rebuildMatches();
    }

    private void rebuildMatches() {
        var entries = displayedView.entries();
        String filter = query.strip().toLowerCase(Locale.ROOT);
        String[] terms = filter.isEmpty() ? new String[0] : filter.split("\\s+");
        int[] indices = new int[entries.size()];
        int size = 0;
        for (int index = 0; index < entries.size(); index++) {
            ItemStack stack = entries.get(index).item();
            if (category.matches(stack) && matchesSearch(stack, terms)) indices[size++] = index;
        }
        matches = Arrays.copyOf(indices, size);
        scrollRow = Math.min(scrollRow, maxScrollRow());
    }

    private static boolean matchesSearch(ItemStack stack, String[] terms) {
        if (terms.length == 0) return true;
        String name = stack.getHoverName().getString().toLowerCase(Locale.ROOT);
        String defaultName = stack.hasCustomHoverName() ? stack.getItem().getName(stack).getString().toLowerCase(Locale.ROOT) : name;
        var id = ForgeRegistries.ITEMS.getKey(stack.getItem());
        String itemId = id == null ? "" : id.toString();
        for (String term : terms) {
            if (!name.contains(term) && !defaultName.contains(term) && !itemId.contains(term)) return false;
        }
        return true;
    }

    private void updateCraftSettings() {
        destination.visible = craftSettingsOpen;
        destination.setMessage(craftDestination());
        if (!craftSettingsOpen && getFocused() == destination) setFocused(null);
    }

    private Component craftDestination() {
        return text(menu.craftToStorage ? "craft.to_storage" : "craft.to_inventory");
    }

    private void send(int action, int mode) {
        GemSpace.CHANNEL.sendToServer(new GemSpace.Action(menu.containerId, displayedView.revision(), action, mode));
    }

    // ------------------------------------------------------------ 渲染

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        updateControls();
        super.render(graphics, mouseX, mouseY, partialTick);
        if (menu.craftFeedback != null && net.minecraft.Util.getMillis() < menu.craftFeedbackUntil) {
            int y = topPos + imageHeight + 3;
            if (y + 16 > height) y = Math.max(2, topPos - 19);
            var lines = font.split(menu.craftFeedback, Math.max(1, Math.min(width - 12, 320)));
            if (y + lines.size() * 10 + 6 > height) y = Math.max(2, topPos - lines.size() * 10 - 8);
            int center = Math.max(width / 4, Math.min(width * 3 / 4, leftPos + imageWidth / 2));
            for (var line : lines) {
                int lineWidth = font.width(line);
                int x = Math.max(4, Math.min(width - lineWidth - 4, center - lineWidth / 2));
                graphics.fill(x - 4, y, x + lineWidth + 4, y + 10, 0xE622192C);
                graphics.drawString(font, line, x, y + 1, TEXT, false);
                y += 10;
            }
        }
        int primary = primarySlotAt(mouseX, mouseY);
        if (primary >= 0 && menu.getCarried().isEmpty()) {
            ItemStack stack = menu.getSlot(primary).getItem();
            if (!stack.isEmpty()) {
                graphics.renderTooltip(font, getTooltipFromItem(minecraft, stack), stack.getTooltipImage(), mouseX, mouseY);
                return;
            }
        }
        int extra = extraSlotAt(mouseX, mouseY);
        if (extra >= 0 && menu.getCarried().isEmpty()) {
            ItemStack stack = menu.getSlot(menu.stationSlots + extra).getItem();
            if (!stack.isEmpty()) {
                graphics.renderTooltip(font, getTooltipFromItem(minecraft, stack), stack.getTooltipImage(), mouseX, mouseY);
                return;
            }
        }
        int feed = feedSlotAt(mouseX, mouseY);
        if (feed >= 0 && menu.getCarried().isEmpty()) {
            ItemStack stack = menu.getSlot(menu.auxStart + feed).getItem();
            if (!stack.isEmpty()) {
                graphics.renderTooltip(font, getTooltipFromItem(minecraft, stack), stack.getTooltipImage(), mouseX, mouseY);
                return;
            }
        }
        int index = entryIndex(cellAt(mouseX, mouseY));
        if (index >= 0 && menu.getCarried().isEmpty()) {
            var entry = displayedView.entries().get(index);
            var tooltip = getTooltipFromItem(minecraft, entry.item());
            tooltip.add(text("amount", entry.count().toString()).withStyle(ChatFormatting.LIGHT_PURPLE));
            graphics.renderTooltip(font, tooltip, entry.item().getTooltipImage(), mouseX, mouseY);
        } else {
            renderTooltip(graphics, mouseX, mouseY);
        }
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int left = leftPos;
        int top = topPos;
        RenderSystem.enableBlend();
        graphics.blit(BACKGROUND, left, top, 0.0F, 0.0F, imageWidth, imageHeight, GemSpaceMenu.WIDTH, GemSpaceMenu.HEIGHT);
        RenderSystem.disableBlend();

        renderPrimary(graphics, mouseX, mouseY);

        if (maxScrollRow() > 0) {
            int thumbX = left + TRACK_X + 1;
            int thumbY = top + GRID_Y + thumbOffset();
            int thumbRight = thumbX + TRACK_WIDTH - 2;
            int thumbBottom = thumbY + thumbHeight();
            int color = draggingScrollbar || overTrack(mouseX, mouseY) ? TEXT : EDGE;
            graphics.fill(thumbX, thumbY, thumbRight, thumbBottom, 0xFF755371);
            graphics.fill(thumbX + 1, thumbY + 1, thumbRight - 1, thumbBottom - 1, color);
        }
        int cell = cellAt(mouseX, mouseY);
        if (cell >= 0) {
            int x = left + gridX(cell) + 1;
            int y = top + gridY(cell) + 1;
            graphics.fill(x, y, x + 16, y + 16, 0x508C709F);
        }
        for (int i = 0; i < ROWS * COLUMNS; i++) {
            int index = entryIndex(i);
            if (index < 0) break;
            var entry = displayedView.entries().get(index);
            int x = left + gridX(i) + 1;
            int y = top + gridY(i) + 1;
            graphics.renderItem(entry.item(), x, y);
            graphics.renderItemDecorations(font, entry.item(), x, y, "");
            String count = entry.count().toString();
            if (!count.equals("1")) renderCount(graphics, count, x, y);
        }
    }

    /** 主工作台：直接画在右侧工作区里。 */
    private void renderPrimary(GuiGraphics graphics, int mouseX, int mouseY) {
        int x = leftPos + 183;
        int y = topPos + 43;
        GemSpaceToolPanel.background(graphics, GemSpaceStation.CRAFTING, x, y);
        GemSpaceToolPanel.symbols(graphics, GemSpaceStation.CRAFTING, leftPos + menu.station.x(1), topPos + menu.station.y(1));
        for (int i = 0; i < menu.stationSlots; i++) {
            renderSlotBox(graphics, menu.station.x(i) - 1, menu.station.y(i) - 1, i == menu.station.result);
            ItemStack stack = menu.getSlot(i).getItem();
            if (stack.isEmpty()) continue;
            graphics.renderItem(stack, leftPos + menu.station.x(i), topPos + menu.station.y(i));
            graphics.renderItemDecorations(font, stack, leftPos + menu.station.x(i), topPos + menu.station.y(i));
        }
        int hovered = primarySlotAt(mouseX, mouseY);
        if (hovered >= 0 && menu.getCarried().isEmpty()) {
            int hx = leftPos + menu.station.x(hovered) + 1;
            int hy = topPos + menu.station.y(hovered) + 1;
            graphics.fill(hx, hy, hx + 16, hy + 16, 0x508C709F);
        }
    }

    private void renderExtra(GuiGraphics graphics, int mouseX, int mouseY) {
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(-leftPos, -topPos, 210);
        int px = leftPos + panelX;
        int py = topPos + panelY;
        GemSpaceToolPanel.background(graphics, menu.extra, px, py);
        GemSpaceToolPanel.symbols(graphics, menu.extra, px, py);
        Component label = menu.extra.icon().getDescription();
        graphics.drawString(font, font.plainSubstrByWidth(label.getString(), 138), px + 9, py + 7, TEXT, false);
        drawFrame(graphics, px + 157, py + 4, 13, 13, SLOT_EDGE, SLOT_FILL);
        graphics.drawString(font, "×", px + 161, py + 6, TEXT, false);
        if (rename != null) {
            drawFrame(graphics, px + 8, py + 20, 95, 15, SLOT_EDGE, SLOT_FILL);
            rename.render(graphics, mouseX, mouseY, 0);
            if (menu.extraMenu instanceof AnvilMenu anvil && anvil.getCost() > 0) {
                graphics.drawString(font, text("cost", anvil.getCost()), px + 9, py + 68, MUTED, false);
            }
        }
        if (menu.extraMenu instanceof net.minecraft.world.inventory.StonecutterMenu stone) {
            renderStoneRecipes(graphics, stone, px, py, mouseX, mouseY);
        }
        int hovered = extraSlotAt(mouseX, mouseY);
        for (int i = 0; i < menu.extraSlots; i++) {
            int sx = px + menu.extra.localX(i);
            int sy = py + menu.extra.localY(i);
            renderSlotBox(graphics, sx - leftPos - 1, sy - topPos - 1, i == menu.extra.result);
            if (i == hovered) graphics.fill(sx, sy, sx + 16, sy + 16, 0x508C709F);
            ItemStack stack = menu.getSlot(menu.stationSlots + i).getItem();
            if (!stack.isEmpty()) {
                graphics.renderItem(stack, sx, sy);
                graphics.renderItemDecorations(font, stack, sx, sy);
            }
        }
        pose.popPose();
    }

    private void renderStoneRecipes(GuiGraphics graphics, net.minecraft.world.inventory.StonecutterMenu stone,
                                    int x, int y, int mouseX, int mouseY) {
        int size = GemSpaceToolPanel.RECIPE_STEP;
        int startX = x + GemSpaceToolPanel.RECIPE_X;
        int startY = y + GemSpaceToolPanel.RECIPE_Y;
        drawFrame(graphics, startX - 2, startY - 2, size * GemSpaceToolPanel.RECIPE_COLUMNS + 3,
                size * GemSpaceToolPanel.RECIPE_ROWS + 3, SLOT_EDGE, SLOT_FILL);
        int first = stoneRow * GemSpaceToolPanel.RECIPE_COLUMNS;
        int hovered = recipeAt(mouseX, mouseY);
        for (int cell = 0; cell < GemSpaceToolPanel.RECIPE_PAGE && first + cell < stone.getNumRecipes(); cell++) {
            int index = first + cell;
            int sx = startX + cell % GemSpaceToolPanel.RECIPE_COLUMNS * size;
            int sy = startY + cell / GemSpaceToolPanel.RECIPE_COLUMNS * size;
            int color = index == stone.getSelectedRecipeIndex() ? 0xFF8B557B : index == hovered ? 0xFF654663 : SLOT_SHADOW;
            graphics.fill(sx, sy, sx + 16, sy + 16, color);
            graphics.renderItem(stone.getRecipes().get(index).getResultItem(menu.owner.level().registryAccess()), sx, sy);
        }
        int track = x + GemSpaceToolPanel.RECIPE_TRACK;
        graphics.fill(track, startY, track + 5, startY + 51, SLOT_FILL);
        int offset = stoneMaxRow() == 0 ? 0 : Math.round(40f * stoneRow / stoneMaxRow());
        graphics.fill(track + 1, startY + offset, track + 4, startY + offset + 11,
                stoneMaxRow() == 0 ? SLOT_EDGE : EDGE);
    }

    private int stoneMaxRow() {
        if (!(menu.extraMenu instanceof net.minecraft.world.inventory.StonecutterMenu stone)) return 0;
        return Math.max(0, (stone.getNumRecipes() + GemSpaceToolPanel.RECIPE_COLUMNS - 1)
                / GemSpaceToolPanel.RECIPE_COLUMNS - GemSpaceToolPanel.RECIPE_ROWS);
    }

    private int recipeAt(double mouseX, double mouseY) {
        if (!extraVisible() || !(menu.extraMenu instanceof net.minecraft.world.inventory.StonecutterMenu stone)) return -1;
        double dx = mouseX - leftPos - panelX - GemSpaceToolPanel.RECIPE_X;
        double dy = mouseY - topPos - panelY - GemSpaceToolPanel.RECIPE_Y;
        int step = GemSpaceToolPanel.RECIPE_STEP;
        if (dx < 0 || dy < 0 || dx >= step * GemSpaceToolPanel.RECIPE_COLUMNS
                || dy >= step * GemSpaceToolPanel.RECIPE_ROWS) return -1;
        int index = (stoneRow + (int) (dy / step)) * GemSpaceToolPanel.RECIPE_COLUMNS + (int) (dx / step);
        return index < stone.getNumRecipes() ? index : -1;
    }

    private void renderFeed(GuiGraphics graphics, int mouseX, int mouseY) {
        int left = leftPos;
        int top = topPos;
        int px = left + feedX;
        int py = top + feedY;
        drawFrame(graphics, px, py, FEED_WIDTH, FEED_HEIGHT, draggingFeed ? TEXT : EDGE, SLOT_FILL);
        graphics.fill(px + 2, py + 2, px + FEED_WIDTH - 2, py + PANEL_TITLE, 0xFF51334F);
        for (int i = 0; i < GemSpaceFeed.WHITELIST_SIZE; i++) {
            int sx = feedX + PANEL_PAD + (i % 4) * CELL_SIZE;
            int sy = feedY + 18 + (i / 4) * CELL_SIZE;
            renderSlotBox(graphics, sx - 1, sy - 1, false);
            ItemStack stack = menu.getSlot(menu.auxStart + i).getItem();
            if (stack.isEmpty()) continue;
            graphics.renderItem(stack, left + sx, top + sy);
        }
        int hovered = feedSlotAt(mouseX, mouseY);
        if (hovered >= 0 && menu.getCarried().isEmpty()) {
            int hx = left + feedX + PANEL_PAD + (hovered % 4) * CELL_SIZE + 1;
            int hy = top + feedY + 18 + (hovered / 4) * CELL_SIZE + 1;
            graphics.fill(hx, hy, hx + 16, hy + 16, 0x508C709F);
        }
    }

    private void renderCount(GuiGraphics graphics, String count, int x, int y) {
        int textWidth = font.width(count);
        float scaleX = Math.min(1.0F, 16.0F / textWidth);
        float scaleY = Math.max(0.7F, scaleX);
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(x + 16, y + 16, 200);
        pose.scale(scaleX, scaleY, 1.0F);
        graphics.drawString(font, count, -textWidth, -8, 0xFFFFFFFF, true);
        pose.popPose();
    }

    private static int gridX(int cell) {
        return GRID_X + cell % COLUMNS * CELL_SIZE;
    }

    private static int gridY(int cell) {
        return GRID_Y + cell / COLUMNS * CELL_SIZE;
    }

    private void renderSlotBox(GuiGraphics graphics, int x, int y, boolean result) {
        x += leftPos;
        y += topPos;
        int right = x + CELL_SIZE;
        int bottom = y + CELL_SIZE;
        graphics.fill(x, y, right, bottom, result ? EDGE : SLOT_EDGE);
        graphics.fill(x + 1, y + 1, right - 1, bottom - 1, SLOT_SHADOW);
        graphics.fill(x + 2, y + 2, right - 1, bottom - 1, SLOT_FILL);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, 8, 7, TEXT, false);
        Component usage = displayedView.recovery() ? text("recovery_count", displayedView.recoveredCount())
                : text("usage", displayedView.count(), displayedView.capacity());
        graphics.drawString(font, usage, 169 - font.width(usage), 7, MUTED, false);
        if (displayedView.revision() != 0 && matches.length == 0 && !isUnfiltered()) {
            graphics.drawCenteredString(font, text("no_results"), 88, GRID_Y + 40, MUTED);
        }
        graphics.drawString(font, menu.station.icon().getDescription(), SIDEBAR_X + 5, 30, TEXT, false);
        if (extraVisible()) renderExtra(graphics, mouseX, mouseY);
        if (feedOpen) {
            var pose = graphics.pose();
            pose.pushPose();
            pose.translate(-leftPos, -topPos, 210);
            renderFeed(graphics, mouseX, mouseY);
            for (Button button : feedButtons) button.render(graphics, mouseX, mouseY, 0);
            int x = leftPos + feedX;
            int y = topPos + feedY;
            graphics.drawString(font, text("feed.title"), x + PANEL_PAD, y + 2, TEXT, false);
            graphics.drawString(font, text("feed.whitelist"), x + PANEL_PAD, y + 54, MUTED, false);
            drawFrame(graphics, x + FEED_WIDTH - 18, y + 3, 13, 13, SLOT_EDGE, SLOT_FILL);
            graphics.drawString(font, "×", x + FEED_WIDTH - 14, y + 5, TEXT, false);
            pose.popPose();
        }
    }

    private boolean isUnfiltered() {
        return category == GemSpaceCategory.ALL && query.isBlank();
    }

    // ------------------------------------------------------------ 坐标

    private int cellAt(double mouseX, double mouseY) {
        if (overPanel(mouseX, mouseY) || overFeed(mouseX, mouseY)) return -1;
        double x = mouseX - leftPos - GRID_X;
        double y = mouseY - topPos - GRID_Y;
        if (x < 0 || x >= COLUMNS * CELL_SIZE || y < 0 || y >= TRACK_HEIGHT) return -1;
        return (int) (x / CELL_SIZE) + (int) (y / CELL_SIZE) * COLUMNS;
    }

    private int entryIndex(int cell) {
        if (cell < 0) return -1;
        int index = scrollRow * COLUMNS + cell;
        return index < matches.length ? matches[index] : -1;
    }

    /** 把虚拟仓库格交给 JEI，物品和坐标与当前筛选、滚动后的画面一致。 */
    StorageHover storageHoverAt(double mouseX, double mouseY) {
        if (!menu.getCarried().isEmpty()) return null;
        refreshView();
        int cell = cellAt(mouseX, mouseY);
        int index = entryIndex(cell);
        if (index < 0) return null;
        return new StorageHover(displayedView.entries().get(index).item(),
                new Rect2i(leftPos + gridX(cell), topPos + gridY(cell), CELL_SIZE, CELL_SIZE));
    }

    record StorageHover(ItemStack stack, Rect2i area) {}

    private int maxScrollRow() {
        return Math.max(0, (matches.length + COLUMNS - 1) / COLUMNS - ROWS);
    }

    private int thumbHeight() {
        return Math.max(12, TRACK_HEIGHT * ROWS / (maxScrollRow() + ROWS));
    }

    private int thumbOffset() {
        return (int) Math.round((TRACK_HEIGHT - thumbHeight()) * (double) scrollRow / maxScrollRow());
    }

    private boolean overTrack(double x, double y) {
        return x >= leftPos + TRACK_X && x < leftPos + TRACK_X + TRACK_WIDTH
                && y >= topPos + GRID_Y && y < topPos + GRID_Y + TRACK_HEIGHT;
    }

    private void dragScrollbar(double mouseY) {
        double offset = mouseY - topPos - GRID_Y - dragOffset;
        int range = TRACK_HEIGHT - thumbHeight();
        if (range > 0) scrollRow = (int) Math.round(Math.max(0, Math.min(offset, range)) * maxScrollRow() / range);
    }

    // ------------------------------------------------------------ 输入

    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top, int button) {
        if (overPanel(mouseX, mouseY) || overFeed(mouseX, mouseY)) return false;
        if (overTab(feeding, mouseX, mouseY)) return false;
        for (Button dock : dockButtons) {
            if (overTab(dock, mouseX, mouseY)) return false;
        }
        return super.hasClickedOutside(mouseX, mouseY, left, top, button);
    }

    private static boolean overTab(Button tab, double x, double y) {
        return tab != null && tab.visible && x >= tab.getX() && x < tab.getX() + tab.getWidth()
                && y >= tab.getY() && y < tab.getY() + tab.getHeight();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (overPanel(mouseX, mouseY) && extraSlotAt(mouseX, mouseY) < 0) {
            if (button != 0) return true;
            double panelMouseX = mouseX - leftPos - panelX;
            double panelMouseY = mouseY - topPos - panelY;
            if (panelMouseX >= 157 && panelMouseX < 170 && panelMouseY >= 4 && panelMouseY < 17) {
                if (menu.getCarried().isEmpty()) send(GemSpaceMenu.STATION + menu.extra.ordinal(), 0);
                return true;
            }
            if (overRename(mouseX, mouseY)) {
                if (rename.mouseClicked(mouseX, mouseY, button)) setFocused(rename);
                return true;
            }
            setFocused(null);
            int recipe = recipeAt(mouseX, mouseY);
            if (recipe >= 0 && menu.extraMenu instanceof net.minecraft.world.inventory.StonecutterMenu stone) {
                send(GemSpaceMenu.STONE_RECIPE - recipe, 0);
            } else if (overStoneTrack(mouseX, mouseY) && stoneMaxRow() > 0) {
                draggingStoneTrack = true;
                scrollStoneTrack(mouseY);
            } else if (mouseY < topPos + panelY + GemSpaceToolPanel.TITLE_HEIGHT) {
                draggingPanel = true;
                panelMoved = true;
                panelGrabX = mouseX - (leftPos + panelX);
                panelGrabY = mouseY - (topPos + panelY);
            }
            return true;
        }
        if (button == 0 && !overFeed(mouseX, mouseY) && !overPanel(mouseX, mouseY)
                && overTrack(mouseX, mouseY) && maxScrollRow() > 0) {
            setFocused(null);
            int offset = thumbOffset();
            int height = thumbHeight();
            double relative = mouseY - topPos - GRID_Y - offset;
            dragOffset = relative >= 0 && relative < height ? relative : height / 2.0;
            draggingScrollbar = true;
            dragScrollbar(mouseY);
            return true;
        }
        int primary = primarySlotAt(mouseX, mouseY);
        if (primary >= 0) {
            setFocused(null);
            ClickType type = button == 0 && hasShiftDown() ? ClickType.QUICK_MOVE : ClickType.PICKUP;
            slotClicked(menu.getSlot(primary), primary, button, type);
            return true;
        }
        int extra = extraSlotAt(mouseX, mouseY);
        if (extra >= 0) {
            setFocused(null);
            int index = menu.stationSlots + extra;
            ClickType type = button == 0 && hasShiftDown() ? ClickType.QUICK_MOVE : ClickType.PICKUP;
            slotClicked(menu.getSlot(index), index, button, type);
            return true;
        }
        int feed = feedSlotAt(mouseX, mouseY);
        if (feed >= 0) {
            setFocused(null);
            int index = menu.auxStart + feed;
            ClickType type = button == 0 && hasShiftDown() ? ClickType.QUICK_MOVE : ClickType.PICKUP;
            slotClicked(menu.getSlot(index), index, button, type);
            return true;
        }
        int cell = cellAt(mouseX, mouseY);
        if (cell >= 0 && (button == 0 || button == 1)) {
            setFocused(null);
            refreshView();
            if (!displayedView.recovery() && !menu.getCarried().isEmpty()) {
                // 仓库格只是视图；有物品在鼠标上时，点击任何一格都存入主仓。
                send(GemSpaceMenu.DEPOSIT, 0);
            } else {
                int index = entryIndex(cell);
                if (index >= 0) send(index, hasShiftDown() ? 2 : button);
            }
            return true;
        }
        if (overFeed(mouseX, mouseY)) {
            if (button != 0) return true;
            double x = mouseX - leftPos - feedX;
            double y = mouseY - topPos - feedY;
            if (x >= FEED_WIDTH - 18 && x < FEED_WIDTH - 5 && y >= 3 && y < 16) {
                setFeedOpen(false);
                return true;
            }
            for (Button control : feedButtons) {
                if (overTab(control, mouseX, mouseY)) return control.mouseClicked(mouseX, mouseY, button);
            }
            setFocused(null);
            draggingFeed = true;
            feedMoved = true;
            feedGrabX = mouseX - (leftPos + feedX);
            feedGrabY = mouseY - (topPos + feedY);
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private boolean overStoneTrack(double mouseX, double mouseY) {
        double x = mouseX - leftPos - panelX - GemSpaceToolPanel.RECIPE_TRACK;
        double y = mouseY - topPos - panelY - GemSpaceToolPanel.RECIPE_Y;
        return x >= 0 && x < 5 && y >= 0 && y < 51;
    }

    private void scrollStoneTrack(double mouseY) {
        double offset = mouseY - topPos - panelY - GemSpaceToolPanel.RECIPE_Y - 5;
        stoneRow = (int) Math.round(stoneMaxRow() * Math.max(0.0, Math.min(1.0, offset / 40.0)));
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        if (button == 0 && draggingStoneTrack) {
            scrollStoneTrack(mouseY);
            return true;
        }
        if (button == 0 && draggingPanel) {
            panelX = (int) Math.round(mouseX - panelGrabX) - leftPos;
            panelY = (int) Math.round(mouseY - panelGrabY) - topPos;
            clampPanel();
            applyPanelLayout();
            return true;
        }
        if (button == 0 && draggingFeed) {
            feedX = (int) Math.round(mouseX - feedGrabX) - leftPos;
            feedY = (int) Math.round(mouseY - feedGrabY) - topPos;
            clampFeed();
            applyFeedLayout();
            return true;
        }
        if (button == 0 && draggingScrollbar) {
            dragScrollbar(mouseY);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0 && draggingStoneTrack) {
            draggingStoneTrack = false;
            return true;
        }
        if (button == 0 && (draggingPanel || draggingFeed)) {
            draggingPanel = false;
            draggingFeed = false;
            return true;
        }
        if (button == 0 && draggingScrollbar) {
            draggingScrollbar = false;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double amount) {
        if (overPanel(x, y)) {
            if (menu.extraMenu instanceof net.minecraft.world.inventory.StonecutterMenu && amount != 0) {
                int rows = Math.max(1, (int) Math.round(Math.abs(amount)));
                stoneRow = Math.max(0, Math.min(stoneMaxRow(), stoneRow + (amount > 0 ? -rows : rows)));
            }
            return true;
        }
        if (overFeed(x, y)) return true;
        if ((cellAt(x, y) >= 0 || overTrack(x, y)) && amount != 0) {
            int rows = Math.max(1, (int) Math.round(Math.abs(amount)));
            scrollRow = Math.max(0, Math.min(maxScrollRow(), scrollRow + (amount > 0 ? -rows : rows)));
            return true;
        }
        return super.mouseScrolled(x, y, amount);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            if (feedOpen) {
                setFeedOpen(false);
                return true;
            }
            if (craftSettingsOpen && craftSettings != null) {
                craftSettingsOpen = false;
                updateCraftSettings();
                return true;
            }
        }
        if (keyCode != GLFW.GLFW_KEY_ESCAPE && keyCode != GLFW.GLFW_KEY_TAB && getFocused() instanceof EditBox field
                && field.canConsumeInput()) {
            field.keyPressed(keyCode, scanCode, modifiers);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
}
