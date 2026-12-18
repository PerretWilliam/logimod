package fr.perret.logimod.module.client;

import fr.perret.logimod.module.ModuleSlot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/** Panel behind the {@link ModuleSlot}s, on the right of a vanilla container screen. */
public final class ModulePanel {
    public static final int COLOR = 0xFFC6C6C6;

    private static final ResourceLocation SLOT_TEXTURE =
            ResourceLocation.withDefaultNamespace("textures/gui/container/generic_54.png");
    private static final int X = ModuleSlot.X - 7;
    private static final int Y = ModuleSlot.Y - 7;
    private static final int WIDTH = 28;

    private ModulePanel() {}

    private static int bottom(int slots) {
        return ModuleSlot.Y + slots * 18 + 7;
    }

    public static void render(GuiGraphics graphics, int left, int top, int slots) {
        if (slots == 0) {
            return;
        }
        int bottom = top + bottom(slots);
        graphics.fill(left + X, top + Y, left + X + WIDTH, bottom, 0xFF000000);
        graphics.fill(left + X, top + Y + 1, left + X + WIDTH - 1, bottom - 1, COLOR);
        for (int i = 0; i < slots; i++) {
            // Slot frame cut from the chest texture.
            graphics.blit(SLOT_TEXTURE, left + ModuleSlot.X - 1, top + ModuleSlot.Y - 1 + i * 18, 7, 17, 18, 18);
        }
    }

    /** The panel lies outside the vanilla frame: a click there is not a click outside the screen. */
    public static boolean contains(double x, double y, int slots) {
        return slots > 0 && x >= X && x < X + WIDTH && y >= Y && y < bottom(slots);
    }
}
