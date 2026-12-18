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

/** Vanilla chest look, twice as wide for a double chest, with page buttons above the grid and a module tab on the left. */
public class ChestScreen extends AbstractContainerScreen<ChestMenu> {
    private static final ResourceLocation BACKGROUND =
            ResourceLocation.withDefaultNamespace("textures/gui/container/generic_54.png");

    /** Left of the first slot in the texture. */
    private static final int BORDER = 7;
    /** A column of the texture with nothing but the background and the horizontal borders. */
    private static final int PLAIN = 5;

    private static final int GRID = 9 * 18;

    private Button previous;
    private Button next;

    public ChestScreen(ChestMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 2 * BORDER + menu.columns() * 18;
        inventoryLabelX = menu.inventoryX();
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
        int right = leftPos + imageWidth - BORDER;
        int bottom = topPos + gridHeight;
        // The grid, repeated over the width, then the player inventory with plain background on both sides.
        for (int x = leftPos + BORDER; x < right; x += GRID) {
            graphics.blit(BACKGROUND, x, topPos, BORDER, 0, GRID, gridHeight);
        }
        graphics.blit(BACKGROUND, leftPos + BORDER, bottom, imageWidth - 2 * BORDER, 96, PLAIN, 126, 1, 96, 256, 256);
        graphics.blit(BACKGROUND, leftPos + menu.inventoryX() - 1, bottom, BORDER, 126, GRID, 96);
        for (int side = 0; side < 2; side++) {
            int x = side == 0 ? leftPos : right;
            int u = side == 0 ? 0 : BORDER + GRID;
            graphics.blit(BACKGROUND, x, topPos, u, 0, BORDER, gridHeight);
            graphics.blit(BACKGROUND, x, bottom, u, 126, BORDER, 96);
        }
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
