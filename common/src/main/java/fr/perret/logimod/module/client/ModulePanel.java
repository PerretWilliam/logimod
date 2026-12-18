package fr.perret.logimod.module.client;

import fr.perret.logimod.module.ModuleSlot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/**
 * Tab holding the {@link ModuleSlot}s, on the left of a vanilla container screen and open towards it: both read as one
 * window. It is cut from the texture of the screen, so it follows the resource packs of the player.
 */
public final class ModulePanel {
    public static final int COLOR = 0xFFC6C6C6;

    /** Thickness of the border of a vanilla screen, first pixels of the background included. */
    private static final int BORDER = 4;

    private static final int SLOT = 18;
    private static final int SLOT_LEFT = ModuleSlot.X - 1;
    private static final int LEFT = SLOT_LEFT - BORDER;
    /** A row and a column of the texture with nothing but the border of the screen and its background. */
    private static final int PLAIN = 5;

    /** How far the tab sticks out of the screen. */
    public static final int WIDTH = -LEFT;

    private static final ResourceLocation SLOT_TEXTURE =
            ResourceLocation.withDefaultNamespace("textures/gui/container/generic_54.png");

    private ModulePanel() {}

    /**
     * Draws the tab over the background of the screen.
     *
     * @param textureHeight height of the screen in its texture, where its bottom border is
     */
    public static void render(
            GuiGraphics graphics, ResourceLocation texture, int textureHeight, int left, int top, int slots) {
        if (slots == 0) {
            return;
        }
        int x = left + LEFT;
        int inner = left + SLOT_LEFT;
        int bottom = top + BORDER + slots * SLOT;
        int bottomV = textureHeight - BORDER;
        // The top border and the background go over the left border of the screen, to open it.
        int openWidth = left + BORDER - inner;
        stretch(graphics, texture, x, top, BORDER, BORDER, 0, 0, BORDER, BORDER);
        stretch(graphics, texture, inner, top, openWidth, BORDER, PLAIN, 0, 1, BORDER);
        stretch(graphics, texture, x, top + BORDER, BORDER, slots * SLOT, 0, PLAIN, BORDER, 1);
        stretch(graphics, texture, inner, top + BORDER, openWidth, slots * SLOT + 1, PLAIN, PLAIN, 1, 1);
        // The bottom border stops on the outline of the screen, which goes on below.
        stretch(graphics, texture, x, bottom, BORDER, BORDER, 0, bottomV, BORDER, BORDER);
        stretch(graphics, texture, inner, bottom + 1, left + 1 - inner, BORDER - 1, PLAIN, bottomV + 1, 1, BORDER - 1);
        for (int i = 0; i < slots; i++) {
            graphics.blit(SLOT_TEXTURE, inner, top + BORDER + i * SLOT, 7, 17, SLOT, SLOT);
        }
    }

    private static void stretch(
            GuiGraphics graphics,
            ResourceLocation texture,
            int x,
            int y,
            int width,
            int height,
            int u,
            int v,
            int uWidth,
            int vHeight) {
        graphics.blit(texture, x, y, width, height, u, v, uWidth, vHeight, 256, 256);
    }

    /** The tab lies outside the vanilla frame: a click there is not a click outside the screen. */
    public static boolean contains(double x, double y, int slots) {
        return slots > 0 && x >= LEFT && x < 0 && y >= 0 && y < 2 * BORDER + slots * SLOT;
    }
}
