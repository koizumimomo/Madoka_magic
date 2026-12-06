package io.madoka.magic.space;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/** 工具面板底图和操作符号。坐标与工位槽布局共用同一原点。 */
final class GemSpaceToolPanel {
    static final int WIDTH = 176;
    static final int HEIGHT = 86;
    static final int TITLE_HEIGHT = 17;
    static final int RECIPE_X = 30;
    static final int RECIPE_Y = 22;
    static final int RECIPE_STEP = 17;
    static final int RECIPE_COLUMNS = 4;
    static final int RECIPE_ROWS = 3;
    static final int RECIPE_PAGE = RECIPE_COLUMNS * RECIPE_ROWS;
    static final int RECIPE_TRACK = 101;
    private static final int INK = 0xFFD9A8CE;

    private GemSpaceToolPanel() {}

    static void background(GuiGraphics graphics, GemSpaceStation station, int x, int y) {
        var texture = ResourceLocation.fromNamespaceAndPath(GemSpace.MOD_ID,
                "textures/gui/gem_space_" + station.name + ".png");
        int width = station == GemSpaceStation.CRAFTING ? 87 : WIDTH;
        int height = station == GemSpaceStation.CRAFTING ? 88 : HEIGHT;
        graphics.blit(texture, x, y, 0.0F, 0.0F, width, height, width, height);
    }

    static void symbols(GuiGraphics graphics, GemSpaceStation station, int x, int y) {
        switch (station) {
            case ANVIL, ARCANE_ANVIL -> {
                int line = y + station.localY(0) + 8;
                graphics.fill(x + 29, line, x + 37, line + 1, INK);
                graphics.fill(x + 32, line - 3, x + 33, line + 4, INK);
                arrow(graphics, x + 63, line);
            }
            case GRINDSTONE -> {
                graphics.fill(x + 19, y + 30, x + 21, y + 61, 0xFF896185);
                graphics.fill(x + 19, y + 45, x + 24, y + 46, INK);
                arrow(graphics, x + 60, y + 45);
            }
            case SMITHING -> arrow(graphics, x + 67, y + 38);
            case CRAFTING -> arrow(graphics, x + 55, y + 26, 7);
            default -> { }
        }
    }

    private static void arrow(GuiGraphics graphics, int x, int y) {
        arrow(graphics, x, y, 15);
    }

    private static void arrow(GuiGraphics graphics, int x, int y, int width) {
        graphics.fill(x, y, x + width, y + 1, INK);
        for (int column = 1; column <= 3; column++) {
            graphics.fill(x + width - 1 - column, y - column, x + width - column, y + column + 1, INK);
        }
    }
}
