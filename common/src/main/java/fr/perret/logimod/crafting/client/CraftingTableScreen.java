package fr.perret.logimod.crafting.client;

import fr.perret.logimod.crafting.CraftingTableMenu;
import fr.perret.logimod.crafting.RecipePattern;
import fr.perret.logimod.material.Material;
import fr.perret.logimod.module.client.ContainerWindow;
import fr.perret.logimod.module.client.ModulePanel;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

/** Recipe modules, which show what they craft, over the ingredients and the results. */
public class CraftingTableScreen extends AbstractContainerScreen<CraftingTableMenu> {
    private static final int SLOT = 18;
    private static final int TEXT = 0x404040;
    private static final int LABEL_GAP = 11;

    private static final int BAR_X = 116;
    private static final int BAR_Y = CraftingTableMenu.RESULTS_Y - 9;
    private static final int BAR_WIDTH = 53;
    private static final int BAR_HEIGHT = 5;

    public CraftingTableScreen(CraftingTableMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageHeight = CraftingTableMenu.INVENTORY_Y + 82;
        inventoryLabelY = CraftingTableMenu.INVENTORY_Y - LABEL_GAP;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
        if (menu.getCarried().isEmpty() && isHovering(BAR_X, BAR_Y, BAR_WIDTH, BAR_HEIGHT, mouseX, mouseY)) {
            graphics.renderTooltip(
                    font, Material.tooltip("crafting_table.cooldown", menu.cooldownTicks()), mouseX, mouseY);
        }
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        ContainerWindow.renderPanel(graphics, leftPos, topPos, imageWidth, imageHeight);
        ModulePanel.render(
                graphics, ContainerWindow.TEXTURE, ContainerWindow.TEXTURE_HEIGHT, leftPos, topPos, menu.moduleSlots());
        for (Slot slot : menu.slots) {
            if (slot.isActive() && slot.x >= 0) {
                graphics.blit(ContainerWindow.TEXTURE, leftPos + slot.x - 1, topPos + slot.y - 1, 7, 17, SLOT, SLOT);
            }
        }
        int x = leftPos + BAR_X;
        int y = topPos + BAR_Y;
        graphics.fill(x, y, x + BAR_WIDTH, y + BAR_HEIGHT, 0xFF373737);
        graphics.fill(x + 1, y + 1, x + BAR_WIDTH, y + BAR_HEIGHT, 0xFFFFFFFF);
        graphics.fill(x + 1, y + 1, x + BAR_WIDTH - 1, y + BAR_HEIGHT - 1, 0xFF8B8B8B);
        int progress = Math.round(menu.progress() * (BAR_WIDTH - 2));
        graphics.fill(x + 1, y + 1, x + 1 + progress, y + BAR_HEIGHT - 1, 0xFF4CAF50);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        ContainerWindow.drawFitted(graphics, font, title, titleLabelX, titleLabelY + 4, imageWidth - 2 * titleLabelX);
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, TEXT, false);
        label(graphics, "ingredients", CraftingTableMenu.INPUTS_Y);
        label(graphics, "results", CraftingTableMenu.RESULTS_Y);
    }

    private void label(GuiGraphics graphics, String key, int slotsY) {
        graphics.drawString(
                font,
                Component.translatable("screen.logimod.crafting_table." + key),
                titleLabelX,
                slotsY - LABEL_GAP,
                TEXT,
                false);
    }

    /** The result inside the frame of the recipe modules, and the crafts a terminal ordered. */
    @Override
    protected void renderSlot(GuiGraphics graphics, Slot slot) {
        super.renderSlot(graphics, slot);
        if (slot.index >= Material.MAX_RECIPES || slot.getItem().isEmpty()) {
            return;
        }
        var pose = graphics.pose();
        RecipePattern.of(slot.getItem()).ifPresent(recipe -> {
            pose.pushPose();
            pose.translate(slot.x + 3, slot.y + 3, 200.0F);
            // Hides the grid drawn on the module.
            graphics.fill(0, 0, 10, 10, 0xFF2E1C0C);
            pose.scale(0.625F, 0.625F, 0.625F);
            graphics.renderFakeItem(recipe.result(), 0, 0);
            pose.popPose();
        });
        int ordered = menu.ordered(slot.index);
        if (ordered > 0) {
            String text = String.valueOf(ordered);
            float scale = Math.min(1.0F, 16.0F / font.width(text));
            pose.pushPose();
            pose.translate(slot.x + 17 - font.width(text) * scale, slot.y + 17 - 8 * scale, 350.0F);
            pose.scale(scale, scale, 1.0F);
            graphics.drawString(font, text, 0, 0, 0xFFFF55, true);
            pose.popPose();
        }
    }

    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int guiLeft, int guiTop, int mouseButton) {
        return !ModulePanel.contains(mouseX - guiLeft, mouseY - guiTop, menu.moduleSlots())
                && super.hasClickedOutside(mouseX, mouseY, guiLeft, guiTop, mouseButton);
    }
}
