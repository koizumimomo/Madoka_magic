package io.madoka.magic.space;

import static io.madoka.magic.space.GemSpaceCraftPreview.text;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

/** 晶匣的只读合成链预览；只有确认按钮会请求服务端执行。 */
final class GemSpaceCraftScreen extends Screen {
    private static final int EDGE = 0xFF906891;
    private static final int TEXT = 0xFFFFD9EB;
    private static final int MUTED = 0xFFD0B7DD;
    private static final int ROW_HEIGHT = 29;
    private static final int PANEL_HEIGHT = 224;

    private final GemSpaceScreen parent;
    private final GemSpaceMenu menu;
    private final ResourceLocation recipe;
    private final ItemStack icon;
    private final boolean smithing;
    private final ResourceLocation trimBase;
    private final ResourceLocation trimAddition;
    private final Pane chain = new Pane(false);
    private final Pane materials = new Pane(true);
    private String quantity = "1";
    private boolean toStorage;
    private boolean compactMaterials;
    private boolean compact;
    private int left, top, panelWidth;
    private int ticket;
    private int countdown = 1;
    private int waitTicks;
    private boolean waiting;
    private boolean confirming;
    private String failure = "";
    private int produced;
    private EditBox amount;
    private Button destination, refresh, confirm, tabs;
    private GemSpaceCraftPreview.Amount hovered;

    private static final class Pane {
        final boolean materials;
        int x, width, page, pages = 1;
        boolean received;
        int next = -1;
        int timeout;
        List<GemSpaceCraftPreview.Row> rows = List.of();
        Button previous, following;

        Pane(boolean materials) { this.materials = materials; }

        void clear() {
            rows = List.of();
            received = false;
            next = -1;
            page = 0;
            pages = 1;
        }
    }

    GemSpaceCraftScreen(GemSpaceScreen parent, ResourceLocation recipe, ItemStack icon, boolean smithing,
                        ResourceLocation trimBase, ResourceLocation trimAddition) {
        super(text("chain.title"));
        this.parent = parent;
        this.menu = parent.getMenu();
        this.recipe = recipe;
        this.icon = icon;
        this.smithing = smithing;
        this.trimBase = trimBase;
        this.trimAddition = trimAddition;
        this.toStorage = menu.craftToStorage;
    }

    GemSpaceScreen parent() { return parent; }

    boolean menuOpen(Minecraft client) {
        return client.player != null && client.player.containerMenu == menu;
    }

    @Override
    protected void init() {
        panelWidth = Math.min(440, width - 8);
        left = (width - panelWidth) / 2;
        top = Math.max(0, (height - PANEL_HEIGHT) / 2);
        compact = panelWidth < 384;
        int right = left + panelWidth - 8;
        int controls = top + 32;
        amount = addRenderableWidget(new EditBox(font, left + 68, controls + 1, 34, 18, text("chain.amount")));
        amount.setMaxLength(2);
        amount.setFilter(s -> s.chars().allMatch(c -> c >= '0' && c <= '9'));
        amount.setValue(quantity);
        amount.setTooltip(Tooltip.create(text("chain.amount_hint", GemSpaceCrafting.MAX_AMOUNT)));
        amount.setResponder(s -> {
            quantity = s;
            invalidate(6);
        });
        destination = button(left + 107, controls, 82, destinationLabel(), b -> {
            toStorage = !toStorage;
            destination.setMessage(destinationLabel());
            invalidate(4);
        });
        refresh = button(left + 194, controls, 54, text("chain.refresh"), b -> invalidate(1));
        button(right - 52, top + 8, 52, text("chain.back"), b -> onClose());
        confirm = button(right - 82, top + 196, 82, text("chain.confirm"), b -> confirm());
        tabs = compact ? button(left + 12, top + 55, 82, tabLabel(), b -> showOtherPane()) : null;
        initPane(chain, left + 8, compact ? panelWidth - 16 : 244);
        initPane(materials, compact ? chain.x : chain.x + chain.width + 5,
                compact ? chain.width : panelWidth - 21 - chain.width);
        updateButtons();
    }

    private Button button(int x, int y, int w, Component label, Button.OnPress onPress) {
        return addRenderableWidget(new GemSpaceButton(x, y, w, 20, label, onPress));
    }

    private void initPane(Pane pane, int x, int w) {
        pane.x = x;
        pane.width = w;
        pane.previous = button(x + w - 44, top + 55, 17, Component.literal("‹"), b -> changePage(pane, -1));
        pane.following = button(x + w - 22, top + 55, 17, Component.literal("›"), b -> changePage(pane, 1));
    }

    private Component destinationLabel() { return text(toStorage ? "to_storage" : "to_inventory"); }

    private Component tabLabel() { return text(compactMaterials ? "chain.steps" : "chain.materials"); }

    private void showOtherPane() {
        compactMaterials = !compactMaterials;
        tabs.setMessage(tabLabel());
        updateButtons();
    }

    private int quantityValue() {
        return quantity.isEmpty() ? 0 : Integer.parseInt(quantity);
    }

    private boolean validQuantity() {
        return quantityValue() >= 1 && quantityValue() <= GemSpaceCrafting.MAX_AMOUNT;
    }

    private void invalidate(int delay) {
        if (confirming) return;
        ticket = GemSpaceClient.nextCraftTicket();
        failure = "";
        chain.clear();
        materials.clear();
        produced = 0;
        waiting = false;
        countdown = Math.max(delay, waitTicks);
        updateButtons();
    }

    @Override
    public void tick() {
        if (!menuOpen(minecraft)) {
            minecraft.setScreen(null);
            return;
        }
        amount.tick();
        if (waitTicks > 0) waitTicks--;
        if (countdown > 0 && --countdown == 0 && validQuantity()) {
            if (ticket == 0) ticket = GemSpaceClient.nextCraftTicket();
            waiting = true;
            waitTicks = 5;
            GemSpace.CHANNEL.sendToServer(new GemSpaceCraftPreview.Request(menu.containerId, ticket, recipe,
                    toStorage, quantityValue(), trimBase, trimAddition));
        }
        for (Pane pane : List.of(chain, materials)) {
            if (pane.next >= 0 && --pane.timeout <= 0) pane.next = -1;
        }
        updateButtons();
    }

    private boolean matches(int menuId, int responseTicket) {
        return menuOpen(minecraft) && menuId == menu.containerId && responseTicket == ticket;
    }

    void apply(GemSpaceCraftPreview.View message) {
        if (!matches(message.menuId(), message.ticket())) return;
        boolean initialMaterial = !materials.received;
        failure = message.failure();
        produced = message.produced();
        if (failure.equals("changed") || failure.equals("busy") || failure.equals("amount_range")) {
            chain.clear();
            materials.clear();
            waiting = false;
            confirming = false;
        } else {
            Pane pane = message.materials() ? materials : chain;
            pane.received = true;
            pane.rows = message.rows();
            pane.page = message.page();
            pane.pages = message.materials() ? message.materialPages() : message.chainPages();
            pane.next = -1;
            waiting = !chain.received || !materials.received;
            if (initialMaterial && message.materials() && compact && chain.rows.isEmpty() && !materials.rows.isEmpty()
                    && !compactMaterials) showOtherPane();
        }
        updateButtons();
    }

    void finish(GemSpace.CraftFeedback message) {
        if (matches(message.menuId(), message.ticket()) && confirming) onClose();
    }

    private void changePage(Pane pane, int delta) {
        int next = pane.page + delta;
        if (!pane.received || pane.next >= 0 || confirming || next < 0 || next >= pane.pages) return;
        pane.next = next;
        pane.timeout = 60;
        GemSpace.CHANNEL.sendToServer(new GemSpaceCraftPreview.Page(menu.containerId, ticket, pane.materials, next));
        updateButtons();
    }

    private void confirm() {
        if (!confirm.active || !menuOpen(minecraft)) return;
        confirming = true;
        GemSpace.CHANNEL.sendToServer(new GemSpaceCraftPreview.Confirm(menu.containerId, ticket));
        updateButtons();
    }

    private void updateButtons() {
        amount.setEditable(!confirming);
        destination.active = !confirming;
        refresh.active = validQuantity() && !confirming;
        confirm.active = !confirming && validQuantity() && chain.received && materials.received && failure.isEmpty() && produced > 0;
        for (Pane pane : List.of(chain, materials)) {
            boolean visible = !compact || pane.materials == compactMaterials;
            boolean enabled = pane.received && !confirming && pane.next < 0;
            pane.previous.visible = pane.following.visible = visible;
            pane.previous.active = enabled && pane.page > 0;
            pane.following.active = enabled && pane.page + 1 < pane.pages;
        }
    }

    @Override
    public void onClose() {
        minecraft.setScreen(menuOpen(minecraft) ? parent : null);
    }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if ((key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) && amount.isFocused()) {
            if (validQuantity() && !confirming) invalidate(1);
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        hovered = null;
        renderBackground(graphics);
        graphics.fill(left, top, left + panelWidth, top + PANEL_HEIGHT, 0xFF21192C);
        graphics.renderOutline(left, top, panelWidth, PANEL_HEIGHT, EDGE);
        graphics.fill(left + 1, top + 1, left + panelWidth - 1, top + 30, 0xFF392642);
        ItemStack display = targetIcon();
        if (!display.isEmpty()) graphics.renderItem(display, left + 9, top + 7);
        drawClipped(graphics, title, left + 30, top + 6, panelWidth - 96, TEXT);
        drawClipped(graphics, display.isEmpty() ? text(smithing ? "chain.smithing" : "chain.crafting") : display.getHoverName(),
                left + 30, top + 18, panelWidth - 96, MUTED);
        drawClipped(graphics, text("chain.amount"), left + 8, top + 38, 58, TEXT);
        if (!compact || !compactMaterials) renderPane(graphics, chain, mouseX, mouseY);
        if (!compact || compactMaterials) renderPane(graphics, materials, mouseX, mouseY);
        Component status = status();
        int statusWidth = panelWidth - 104;
        var lines = font.split(status, Math.max(1, statusWidth));
        int color = failure.isEmpty() && validQuantity() ? MUTED : 0xFFFFAAA5;
        for (int i = 0; i < Math.min(2, lines.size()); i++) {
            graphics.drawString(font, lines.get(i), left + 8, top + 196 + i * 10, color, false);
        }
        super.render(graphics, mouseX, mouseY, partialTick);
        if (hovered != null) {
            var stack = hovered.item();
            var description = new java.util.ArrayList<>(getTooltipFromItem(minecraft, stack));
            description.add(text("chain.count", hovered.count()).copy().withStyle(ChatFormatting.LIGHT_PURPLE));
            graphics.renderTooltip(font, description, stack.getTooltipImage(), stack, mouseX, mouseY);
        } else if (lines.size() > 2 && mouseX >= left + 8 && mouseX < left + 8 + statusWidth
                && mouseY >= top + 196 && mouseY < top + 218) {
            graphics.renderTooltip(font, status, mouseX, mouseY);
        }
    }

    private Component status() {
        if (confirming) return text("chain.confirming");
        if (!validQuantity()) return text("chain.amount_hint", GemSpaceCrafting.MAX_AMOUNT);
        if (!failure.isEmpty()) return text(failure);
        if (countdown > 0 || waiting) return text("chain.loading");
        return text(produced > quantityValue() ? "chain.rounded" : "chain.ready", produced);
    }

    private ItemStack targetIcon() {
        for (var row : chain.rows) if (row.target()) return row.output().item();
        return icon;
    }

    private void renderPane(GuiGraphics graphics, Pane pane, int mouseX, int mouseY) {
        int x = pane.x;
        int y = top + 54;
        int h = compact ? 142 : 138;
        graphics.fill(x, y, x + pane.width, y + h, 0xFF181321);
        graphics.renderOutline(x, y, pane.width, h, EDGE);
        drawClipped(graphics, text(pane.materials ? "chain.materials" : "chain.steps"), x + (compact ? 91 : 5), y + 7,
                pane.width - (compact ? 174 : 90), TEXT);
        if (pane.pages > 1) {
            graphics.drawString(font, (pane.page + 1) + "/" + pane.pages, x + pane.width - 82, y + 7, MUTED, false);
        }
        for (int i = 0; i < pane.rows.size(); i++) {
            var row = pane.rows.get(i);
            int rowY = y + 22 + i * ROW_HEIGHT;
            // 极窄界面上切换页签的按钮在面板外，不挡材料或工序。
            graphics.fill(x + 3, rowY, x + pane.width - 3, rowY + ROW_HEIGHT - 1,
                    row.target() ? 0xFF413052 : (i & 1) == 0 ? 0xFF2B2137 : 0xFF241B30);
            if (pane.materials) renderMaterial(graphics, pane, row, rowY, mouseX, mouseY);
            else renderStep(graphics, pane, row, rowY, mouseX, mouseY);
        }
    }

    private void renderStep(GuiGraphics graphics, Pane pane, GemSpaceCraftPreview.Row row, int y, int mouseX, int mouseY) {
        int x = pane.x + 6;
        graphics.drawString(font, text(row.smithing() ? "chain.step_smithing" : "chain.step_crafting", row.number()),
                x, y + 1, MUTED, false);
        int itemY = y + 11;
        int inputX = x;
        for (var input : row.inputs()) {
            drawStack(graphics, input, inputX, itemY, mouseX, mouseY);
            inputX += 21;
        }
        int outX = pane.x + pane.width - 25;
        graphics.drawString(font, "→", outX - 16, y + 14, TEXT, false);
        drawStack(graphics, row.output(), outX, itemY, mouseX, mouseY);
    }

    private void renderMaterial(GuiGraphics graphics, Pane pane, GemSpaceCraftPreview.Row row, int y, int mouseX, int mouseY) {
        var stack = row.output();
        int x = pane.x + 6;
        boolean hasStack = !stack.item().isEmpty();
        if (hasStack) drawStack(graphics, stack, x, y + 7, mouseX, mouseY);
        Component name = hasStack ? stack.item().getHoverName() : text(row.smithing() ? switch (row.number()) {
            case 1 -> "chain.template";
            case 2 -> "chain.base";
            default -> "chain.addition";
        } : "unknown_material");
        int labelX = x + (hasStack ? 23 : 0);
        int max = pane.x + pane.width - labelX - 6;
        String key = switch (row.kind()) {
            case OUTPUT -> "chain.output";
            case CONSUME -> "chain.consume";
            case LEFTOVER -> "chain.leftover";
            default -> "chain.shortage";
        };
        drawClipped(graphics, text(key, stack.count()), labelX, y + 4, max,
                row.kind() == GemSpaceCraftPreview.Kind.SHORTAGE ? 0xFFFFAAA5 : MUTED);
        drawClipped(graphics, name, labelX, y + 16, max, TEXT);
    }

    private void drawStack(GuiGraphics graphics, GemSpaceCraftPreview.Amount stack, int x, int y, int mouseX, int mouseY) {
        if (stack.item().isEmpty()) return;
        graphics.renderItem(stack.item(), x, y);
        if (stack.count() > 1) graphics.renderItemDecorations(font, stack.item(), x, y, Integer.toString(stack.count()));
        if (mouseX >= x && mouseX < x + 17 && mouseY >= y && mouseY < y + 17) hovered = stack;
    }

    private void drawClipped(GuiGraphics graphics, Component value, int x, int y, int max, int color) {
        if (max <= 0) return;
        if (font.width(value) <= max) graphics.drawString(font, value, x, y, color, false);
        else graphics.drawString(font, font.plainSubstrByWidth(value.getString(), Math.max(0, max - font.width("…"))) + "…",
                x, y, color, false);
    }
}
