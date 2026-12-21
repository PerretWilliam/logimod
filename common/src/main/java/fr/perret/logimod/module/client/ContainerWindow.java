package fr.perret.logimod.module.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * The window of a vanilla chest, with any number of rows and an optional scroll bar on the right of the slots. Cut from
 * the vanilla textures, so it follows the resource packs of the player.
 */
public final class ContainerWindow {
    private static final int TEXT = 0x404040;
    private static final float MIN_TEXT_SCALE = 0.55F;
    public static final ResourceLocation TEXTURE =
            ResourceLocation.withDefaultNamespace("textures/gui/container/generic_54.png");
    /** Height of the window in its texture. */
    public static final int TEXTURE_HEIGHT = 222;

    private static final int TEXTURE_WIDTH = 176;
    private static final ResourceLocation SCROLLER =
            ResourceLocation.withDefaultNamespace("container/creative_inventory/scroller");

    private static final int SLOT = 18;
    /** Right border of the window in the texture, after the last slot. */
    private static final int BORDER = 7;

    private static final int GRID_RIGHT = BORDER + 9 * SLOT;
    private static final int GRID_TOP = 17;
    /** A row and a column of the texture with nothing but the background and the borders. */
    private static final int PLAIN = 5;
    /** Thickness of the border alone, first pixels of the background included. */
    private static final int EDGE = 4;

    private static final int SCROLL_AREA = 18;
    private static final int TRACK_X = GRID_RIGHT + 4;
    private static final int TRACK_WIDTH = 14;
    private static final int SCROLLER_WIDTH = 12;
    private static final int SCROLLER_HEIGHT = 15;

    private ContainerWindow() {}

    public static int width(boolean scrolls) {
        return GRID_RIGHT + BORDER + (scrolls ? SCROLL_AREA : 0);
    }

    public static int height(int rows) {
        return 114 + rows * SLOT;
    }

    public static void render(GuiGraphics graphics, int left, int top, int rows, boolean scrolls) {
        int gridHeight = rows * SLOT + GRID_TOP;
        renderSection(graphics, left, top, 0, gridHeight, width(scrolls));
        renderSection(graphics, left, top + gridHeight, 126, 96, width(scrolls));
    }

    /** A horizontal band of the window, with plain background between the slots and the right border if it is wider. */
    private static void renderSection(GuiGraphics graphics, int left, int y, int v, int height, int width) {
        int border = width - BORDER;
        graphics.blit(TEXTURE, left, y, 0, v, GRID_RIGHT, height);
        if (border > GRID_RIGHT) {
            stretch(graphics, left + GRID_RIGHT, y, border - GRID_RIGHT, height, PLAIN, v, 1, height);
        }
        graphics.blit(TEXTURE, left + border, y, GRID_RIGHT, v, BORDER, height);
    }

    public static void renderScrollBar(GuiGraphics graphics, int left, int top, int rows, int scroll, int maxScroll) {
        int x = left + TRACK_X;
        int y = top + GRID_TOP;
        int height = rows * SLOT;
        // The track is a slot of the texture, stretched: its first 13 columns, then its right edge.
        renderTrack(graphics, x, y, height, BORDER, TRACK_WIDTH - 1);
        renderTrack(graphics, x + TRACK_WIDTH - 1, y, height, BORDER + SLOT - 1, 1);
        int range = height - 2 - SCROLLER_HEIGHT;
        int offset = maxScroll == 0 ? 0 : range * scroll / maxScroll;
        graphics.blitSprite(SCROLLER, x + 1, y + 1 + offset, SCROLLER_WIDTH, SCROLLER_HEIGHT);
    }

    private static void renderTrack(GuiGraphics graphics, int x, int y, int height, int u, int width) {
        graphics.blit(TEXTURE, x, y, u, GRID_TOP, width, 1);
        stretch(graphics, x, y + 1, width, height - 2, u, GRID_TOP + 1, width, 1);
        graphics.blit(TEXTURE, x, y + height - 1, u, GRID_TOP + SLOT - 1, width, 1);
    }

    /** Coordinates are relative to the window. */
    public static boolean isOverScrollBar(double x, double y, int rows) {
        return x >= TRACK_X && x < TRACK_X + TRACK_WIDTH && y >= GRID_TOP && y < GRID_TOP + rows * SLOT;
    }

    /** First row to show when the scroll bar is dragged to a height, relative to the window. */
    public static int scrollAt(double y, int rows, int maxScroll) {
        double position = (y - GRID_TOP - 1 - SCROLLER_HEIGHT / 2.0) / (rows * SLOT - 2 - SCROLLER_HEIGHT);
        return (int) Math.round(position * maxScroll);
    }

    /** An empty window of any size. */
    public static void renderPanel(GuiGraphics graphics, int x, int y, int width, int height) {
        int right = x + width - EDGE;
        int bottom = y + height - EDGE;
        int innerWidth = width - 2 * EDGE;
        int innerHeight = height - 2 * EDGE;
        int u = TEXTURE_WIDTH - EDGE;
        int v = TEXTURE_HEIGHT - EDGE;
        stretch(graphics, x, y, EDGE, EDGE, 0, 0, EDGE, EDGE);
        stretch(graphics, x + EDGE, y, innerWidth, EDGE, PLAIN, 0, 1, EDGE);
        stretch(graphics, right, y, EDGE, EDGE, u, 0, EDGE, EDGE);
        stretch(graphics, x, y + EDGE, EDGE, innerHeight, 0, PLAIN, EDGE, 1);
        stretch(graphics, x + EDGE, y + EDGE, innerWidth, innerHeight, PLAIN, PLAIN, 1, 1);
        stretch(graphics, right, y + EDGE, EDGE, innerHeight, u, PLAIN, EDGE, 1);
        stretch(graphics, x, bottom, EDGE, EDGE, 0, v, EDGE, EDGE);
        stretch(graphics, x + EDGE, bottom, innerWidth, EDGE, PLAIN, v, 1, EDGE);
        stretch(graphics, right, bottom, EDGE, EDGE, u, v, EDGE, EDGE);
    }

    private static void stretch(
            GuiGraphics graphics, int x, int y, int width, int height, int u, int v, int uWidth, int vHeight) {
        graphics.blit(TEXTURE, x, y, width, height, u, v, uWidth, vHeight, 256, 256);
    }

    /** Shrinks a name before cutting it: its end often tells the material. */
    public static void drawFitted(GuiGraphics graphics, Font font, Component name, int x, int centerY, int maxWidth) {
        String text = name.getString();
        float scale = Math.clamp((float) maxWidth / Math.max(1, font.width(text)), MIN_TEXT_SCALE, 1.0F);
        int available = (int) (maxWidth / scale);
        if (font.width(text) > available + 1) {
            text = font.plainSubstrByWidth(text, available - font.width("…")) + "…";
        }
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(x, centerY - 4 * scale, 0.0F);
        pose.scale(scale, scale, 1.0F);
        graphics.drawString(font, text, 0, 0, TEXT, false);
        pose.popPose();
    }
}
