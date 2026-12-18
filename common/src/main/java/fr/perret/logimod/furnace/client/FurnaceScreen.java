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

/** Vanilla furnace screen widened for the module slots; hovering the arrow shows the speed and the consumption. */
public class FurnaceScreen extends AbstractFurnaceScreen<FurnaceMenu> {
    private static final ResourceLocation BACKGROUND =
            ResourceLocation.withDefaultNamespace("textures/gui/container/furnace.png");

    public FurnaceScreen(FurnaceMenu menu, Inventory inventory, Component title) {
        super(
                menu,
                new SmeltingRecipeBookComponent() {
                    /** The open book touches the left of the screen: the extra width must only grow to the right. */
                    @Override
                    public int updateScreenPosition(int width, int imageWidth) {
                        return super.updateScreenPosition(width, isVisible() ? ModulePanel.VANILLA_WIDTH : imageWidth);
                    }
                },
                inventory,
                title,
                BACKGROUND,
                ResourceLocation.withDefaultNamespace("container/furnace/lit_progress"),
                ResourceLocation.withDefaultNamespace("container/furnace/burn_progress"));
    }

    /** The slot count arrives just after the screen opens: the first frame already has the right width. */
    private void fitWidth() {
        int width = ModulePanel.screenWidth(menu.moduleSlots());
        if (imageWidth != width) {
            imageWidth = width;
            rebuildWidgets();
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        fitWidth();
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        super.renderBg(graphics, partialTick, mouseX, mouseY);
        if (menu.moduleSlots() > 0) {
            ModulePanel.widen(graphics, BACKGROUND, leftPos, topPos, 0, imageHeight);
            ModulePanel.renderSlots(graphics, leftPos, topPos, menu.moduleSlots());
        }
    }

    @Override
    protected void renderTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderTooltip(graphics, mouseX, mouseY);
        if (menu.getCarried().isEmpty() && isHovering(79, 34, 24, 16, mouseX, mouseY)) {
            graphics.renderComponentTooltip(font, FurnaceModuleItem.describe(menu.stats()), mouseX, mouseY);
        }
    }
}
