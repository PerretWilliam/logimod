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

/** Vanilla chest look, with page buttons above the grid, widened for the module slots. */
public class ChestScreen extends AbstractContainerScreen<ChestMenu> {
    private static final ResourceLocation BACKGROUND =
            ResourceLocation.withDefaultNamespace("textures/gui/container/generic_54.png");

    private static final int BACKGROUND_COLOR = 0xFFC6C6C6;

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
                        .bounds(leftPos + ModulePanel.VANILLA_WIDTH - 8 - 12 - 26 - 12, y, 12, 12)
                        .build());
        next = addRenderableWidget(Button.builder(Component.literal(">"), button -> click(ChestMenu.NEXT_PAGE_BUTTON))
                .bounds(leftPos + ModulePanel.VANILLA_WIDTH - 8 - 12, y, 12, 12)
                .build());
        updateButtons();
    }

    /** The slot count arrives just after the screen opens: the first frame already has the right width. */
    private void fitWidth() {
        int width = ModulePanel.screenWidth(menu.moduleSlots());
        if (imageWidth != width) {
            imageWidth = width;
            rebuildWidgets();
        }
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
        fitWidth();
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderLabels(graphics, mouseX, mouseY);
        if (menu.pageCount() > 1) {
            String page = (menu.page() + 1) + "/" + menu.pageCount();
            int centerX = ModulePanel.VANILLA_WIDTH - 8 - 12 - 13;
            graphics.drawString(font, page, centerX - font.width(page) / 2, 6, 0x404040, false);
        }
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int gridHeight = menu.rows() * 18 + 17;
        graphics.blit(BACKGROUND, leftPos, topPos, 0, 0, ModulePanel.VANILLA_WIDTH, gridHeight);
        graphics.blit(BACKGROUND, leftPos, topPos + gridHeight, 0, 126, ModulePanel.VANILLA_WIDTH, 96);
        // Hide the slots past the end of the inventory on the last page.
        for (int i = 0; i < menu.pageSlots(); i++) {
            Slot slot = menu.getSlot(i);
            if (!slot.isActive()) {
                graphics.fill(
                        leftPos + slot.x - 1,
                        topPos + slot.y - 1,
                        leftPos + slot.x + 17,
                        topPos + slot.y + 17,
                        BACKGROUND_COLOR);
            }
        }
        if (menu.moduleSlots() > 0) {
            ModulePanel.widen(graphics, BACKGROUND, leftPos, topPos, 0, gridHeight);
            ModulePanel.widen(graphics, BACKGROUND, leftPos, topPos + gridHeight, 126, 96);
            ModulePanel.renderSlots(graphics, leftPos, topPos, menu.moduleSlots());
        }
    }
}
