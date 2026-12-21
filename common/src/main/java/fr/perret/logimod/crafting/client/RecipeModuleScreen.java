package fr.perret.logimod.crafting.client;

import fr.perret.logimod.crafting.RecipeModuleMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

/** The grid of a vanilla crafting table, whose items are only shown. */
public class RecipeModuleScreen extends AbstractContainerScreen<RecipeModuleMenu> {
    private static final ResourceLocation BACKGROUND =
            ResourceLocation.withDefaultNamespace("textures/gui/container/crafting_table.png");

    public RecipeModuleScreen(RecipeModuleMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        titleLabelX = 29;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
        if (isInvalid() && isHovering(90, 35, 24, 16, mouseX, mouseY)) {
            graphics.renderTooltip(font, Component.translatable("tooltip.logimod.recipe.invalid"), mouseX, mouseY);
        }
    }

    private boolean isInvalid() {
        return !menu.getSlot(RecipeModuleMenu.RESULT).hasItem()
                && menu.slots.subList(0, RecipeModuleMenu.RESULT).stream().anyMatch(slot -> slot.hasItem());
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.blit(BACKGROUND, leftPos, topPos, 0, 0, imageWidth, imageHeight);
        if (isInvalid()) {
            graphics.drawCenteredString(font, "✖", leftPos + 101, topPos + 39, 0xFF5555);
        }
    }
}
