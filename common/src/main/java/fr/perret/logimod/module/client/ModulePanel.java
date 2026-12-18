package fr.perret.logimod.module.client;

import fr.perret.logimod.module.ModuleSlot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/**
 * Widens a vanilla container screen to make room for the {@link ModuleSlot}s inside its frame. Everything is cut from
 * the texture of the screen, so the result follows the resource packs of the player.
 */
public final class ModulePanel {
    /** Width of the vanilla screens, without modules. */
    public static final int VANILLA_WIDTH = 176;

    private static final int EXTRA_WIDTH = 24;
    /** The right border starts after the last column of slots; its first pixels are plain background. */
    private static final int BORDER_U = 169;

    private static final int BORDER_WIDTH = VANILLA_WIDTH - BORDER_U;
    private static final int TEXTURE_SIZE = 256;
    private static final ResourceLocation SLOT_TEXTURE =
            ResourceLocation.withDefaultNamespace("textures/gui/container/generic_54.png");

    private ModulePanel() {}

    /** Width of a screen with this number of module slots. */
    public static int screenWidth(int slots) {
        return slots == 0 ? VANILLA_WIDTH : VANILLA_WIDTH + EXTRA_WIDTH;
    }

    /**
     * Redraws the right border further right and fills the gap by stretching one column of the texture.
     *
     * @param v first row of the part of the texture drawn at {@code y}
     */
    public static void widen(GuiGraphics graphics, ResourceLocation texture, int left, int y, int v, int height) {
        int x = left + BORDER_U;
        graphics.blit(texture, x, y, EXTRA_WIDTH, height, BORDER_U, v, 1, height, TEXTURE_SIZE, TEXTURE_SIZE);
        graphics.blit(texture, x + EXTRA_WIDTH, y, BORDER_U, v, BORDER_WIDTH, height);
    }

    public static void renderSlots(GuiGraphics graphics, int left, int top, int slots) {
        for (int i = 0; i < slots; i++) {
            graphics.blit(SLOT_TEXTURE, left + ModuleSlot.X - 1, top + ModuleSlot.Y - 1 + i * 18, 7, 17, 18, 18);
        }
    }
}
