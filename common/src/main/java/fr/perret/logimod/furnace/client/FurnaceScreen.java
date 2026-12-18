package fr.perret.logimod.furnace.client;

import fr.perret.logimod.furnace.FurnaceMenu;
import fr.perret.logimod.furnace.FurnaceModuleItem;
import fr.perret.logimod.module.client.ModulePanel;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractFurnaceScreen;
import net.minecraft.client.gui.screens.recipebook.SmeltingRecipeBookComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.InventoryMenu;

/** Vanilla furnace screen with a module tab on the left; hovering the arrow shows the speed and the consumption. */
public class FurnaceScreen extends AbstractFurnaceScreen<FurnaceMenu> {
    private static final ResourceLocation BACKGROUND =
            ResourceLocation.withDefaultNamespace("textures/gui/container/furnace.png");

    // The lava tank, right of the result slot.
    private static final int TANK_X = 151;
    private static final int TANK_Y = 17;
    private static final int TANK_WIDTH = 16;
    private static final int TANK_HEIGHT = 50;

    public FurnaceScreen(FurnaceMenu menu, Inventory inventory, Component title) {
        super(
                menu,
                new SmeltingRecipeBookComponent() {
                    /** The open book touches the left of the screen: leaves room for the module tab. */
                    @Override
                    public int updateScreenPosition(int width, int imageWidth) {
                        return super.updateScreenPosition(width, imageWidth) + (isVisible() ? ModulePanel.WIDTH : 0);
                    }
                },
                inventory,
                title,
                BACKGROUND,
                ResourceLocation.withDefaultNamespace("container/furnace/lit_progress"),
                ResourceLocation.withDefaultNamespace("container/furnace/burn_progress"));
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        super.renderBg(graphics, partialTick, mouseX, mouseY);
        ModulePanel.render(graphics, BACKGROUND, imageHeight, leftPos, topPos, menu.moduleSlots());
        if (menu.stats().lavaCapacity() > 0) {
            renderTank(graphics, leftPos + TANK_X, topPos + TANK_Y);
        }
    }

    /** A recess like a slot, filled with lava from the bottom. */
    private void renderTank(GuiGraphics graphics, int x, int y) {
        int right = x + TANK_WIDTH;
        int bottom = y + TANK_HEIGHT;
        graphics.fill(x - 1, y - 1, right, bottom, 0xFF373737);
        graphics.fill(x, y, right + 1, bottom + 1, 0xFFFFFFFF);
        graphics.fill(x, y, right, bottom, 0xFF8B8B8B);
        int capacity = menu.stats().lavaCapacity();
        int level = Math.min(TANK_HEIGHT, (int) Math.ceil((double) menu.lava() * TANK_HEIGHT / capacity));
        var lava = minecraft
                .getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
                .apply(ResourceLocation.withDefaultNamespace("block/lava_still"));
        graphics.enableScissor(x, bottom - level, right, bottom);
        for (int top = bottom - 16; top > y - 16; top -= 16) {
            graphics.blit(x, top, 0, TANK_WIDTH, 16, lava);
        }
        graphics.disableScissor();
    }

    @Override
    protected void renderTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderTooltip(graphics, mouseX, mouseY);
        int capacity = menu.stats().lavaCapacity();
        if (capacity > 0 && isHovering(TANK_X, TANK_Y, TANK_WIDTH, TANK_HEIGHT, mouseX, mouseY)) {
            graphics.renderTooltip(
                    font,
                    Component.translatable("tooltip.logimod.furnace.lava", menu.lava(), capacity),
                    mouseX,
                    mouseY);
        }
        if (menu.getCarried().isEmpty() && isHovering(79, 34, 24, 16, mouseX, mouseY)) {
            graphics.renderComponentTooltip(font, FurnaceModuleItem.describe(menu.stats()), mouseX, mouseY);
        }
    }

    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int guiLeft, int guiTop, int mouseButton) {
        return !ModulePanel.contains(mouseX - guiLeft, mouseY - guiTop, menu.moduleSlots())
                && super.hasClickedOutside(mouseX, mouseY, guiLeft, guiTop, mouseButton);
    }
}
