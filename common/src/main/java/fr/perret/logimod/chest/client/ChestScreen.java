package fr.perret.logimod.chest.client;

import fr.perret.logimod.chest.ChestMenu;
import fr.perret.logimod.module.client.ModulePanel;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

/** Vanilla chest look, with page buttons above the grid and a module tab on the left. */
public class ChestScreen extends AbstractContainerScreen<ChestMenu> {
    private static final ResourceLocation BACKGROUND =
            ResourceLocation.withDefaultNamespace("textures/gui/container/generic_54.png");

    private Button previous;
    private Button next;

    public ChestScreen(ChestMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageHeight = 114 + menu.rows() * 18;
        inventoryLabelY = imageHeight - 94;
    }

    @Override
    protected void init() {
        super.init();
        int y = topPos + 4;
        previous = addRenderableWidget(
                Button.builder(Component.literal("<"), button -> click(ChestMenu.PREVIOUS_PAGE_BUTTON))
                        .bounds(leftPos + imageWidth - 8 - 12 - 26 - 12, y, 12, 12)
                        .build());
        next = addRenderableWidget(Button.builder(Component.literal(">"), button -> click(ChestMenu.NEXT_PAGE_BUTTON))
                .bounds(leftPos + imageWidth - 8 - 12, y, 12, 12)
                .build());
        updateButtons();
    }

    private void click(int button) {
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
    }

    private void updateButtons() {
        boolean paged = menu.pageCount() > 1;
        previous.visible = paged;
        next.visible = paged;
        previous.active = menu.page() > 0;
        next.active = menu.page() < menu.pageCount() - 1;
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        updateButtons();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderLabels(graphics, mouseX, mouseY);
        if (menu.pageCount() > 1) {
            String page = (menu.page() + 1) + "/" + menu.pageCount();
            int centerX = imageWidth - 8 - 12 - 13;
            graphics.drawString(font, page, centerX - font.width(page) / 2, 6, 0x404040, false);
        }
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int gridHeight = menu.rows() * 18 + 17;
        graphics.blit(BACKGROUND, leftPos, topPos, 0, 0, imageWidth, gridHeight);
        graphics.blit(BACKGROUND, leftPos, topPos + gridHeight, 0, 126, imageWidth, 96);
        // Hide the slots past the end of the inventory on the last page.
        for (int i = 0; i < menu.pageSlots(); i++) {
            Slot slot = menu.getSlot(i);
            if (!slot.isActive()) {
                graphics.fill(
                        leftPos + slot.x - 1,
                        topPos + slot.y - 1,
                        leftPos + slot.x + 17,
                        topPos + slot.y + 17,
                        ModulePanel.COLOR);
            }
        }
        ModulePanel.render(graphics, BACKGROUND, 222, leftPos, topPos, menu.moduleSlots());
    }

    /** The module panel lies outside the vanilla frame: a click there is not a click outside the screen. */
    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int guiLeft, int guiTop, int mouseButton) {
        return !ModulePanel.contains(mouseX - guiLeft, mouseY - guiTop, menu.moduleSlots())
                && super.hasClickedOutside(mouseX, mouseY, guiLeft, guiTop, mouseButton);
    }
}
