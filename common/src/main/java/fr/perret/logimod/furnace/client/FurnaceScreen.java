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

/** Vanilla furnace screen with a module panel; hovering the arrow shows the speed and the consumption. */
public class FurnaceScreen extends AbstractFurnaceScreen<FurnaceMenu> {
    public FurnaceScreen(FurnaceMenu menu, Inventory inventory, Component title) {
        super(
                menu,
                new SmeltingRecipeBookComponent(),
                inventory,
                title,
                ResourceLocation.withDefaultNamespace("textures/gui/container/furnace.png"),
                ResourceLocation.withDefaultNamespace("container/furnace/lit_progress"),
                ResourceLocation.withDefaultNamespace("container/furnace/burn_progress"));
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        super.renderBg(graphics, partialTick, mouseX, mouseY);
        ModulePanel.render(graphics, leftPos, topPos, menu.moduleSlots());
    }

    @Override
    protected void renderTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderTooltip(graphics, mouseX, mouseY);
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
