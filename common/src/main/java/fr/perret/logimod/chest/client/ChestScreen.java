package fr.perret.logimod.chest.client;

import fr.perret.logimod.chest.ChestMenu;
import fr.perret.logimod.module.client.ContainerWindow;
import fr.perret.logimod.module.client.ModulePanel;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import org.lwjgl.glfw.GLFW;

/**
 * Vanilla chest look, with a module tab on the left. Above 6 rows, the window is a bit wider to hold the scroll bar of
 * the creative inventory: mouse wheel, drag, or page up and down.
 */
public class ChestScreen extends AbstractContainerScreen<ChestMenu> {
    /** First row asked to the server, ahead of the one of the menu until it answers. */
    private int scroll;

    private boolean dragging;

    public ChestScreen(ChestMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = ContainerWindow.width(menu.scrolls());
        imageHeight = ContainerWindow.height(menu.rows());
        inventoryLabelY = imageHeight - 94;
    }

    private void scrollTo(int row) {
        int target = Math.clamp(row, 0, menu.maxScroll());
        if (target != scroll) {
            scroll = target;
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, target);
        }
    }

    private void scrollToMouse(double mouseY) {
        scrollTo(ContainerWindow.scrollAt(mouseY - topPos, menu.rows(), menu.maxScroll()));
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (super.mouseScrolled(mouseX, mouseY, scrollX, scrollY)) {
            return true;
        }
        if (!menu.scrolls() || scrollY == 0) {
            return false;
        }
        scrollTo(scroll - (int) Math.signum(scrollY));
        return true;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (menu.scrolls()
                && button == 0
                && ContainerWindow.isOverScrollBar(mouseX - leftPos, mouseY - topPos, menu.rows())) {
            dragging = true;
            scrollToMouse(mouseY);
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (dragging) {
            scrollToMouse(mouseY);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (dragging && button == 0) {
            dragging = false;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (menu.scrolls() && (keyCode == GLFW.GLFW_KEY_PAGE_UP || keyCode == GLFW.GLFW_KEY_PAGE_DOWN)) {
            scrollTo(scroll + (keyCode == GLFW.GLFW_KEY_PAGE_UP ? -menu.rows() : menu.rows()));
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        ContainerWindow.render(graphics, leftPos, topPos, menu.rows(), menu.scrolls());
        if (menu.scrolls()) {
            ContainerWindow.renderScrollBar(graphics, leftPos, topPos, menu.rows(), scroll, menu.maxScroll());
        }
        ModulePanel.render(
                graphics, ContainerWindow.TEXTURE, ContainerWindow.TEXTURE_HEIGHT, leftPos, topPos, menu.moduleSlots());
    }

    /** The module panel lies outside the vanilla frame: a click there is not a click outside the screen. */
    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int guiLeft, int guiTop, int mouseButton) {
        return !ModulePanel.contains(mouseX - guiLeft, mouseY - guiTop, menu.moduleSlots())
                && super.hasClickedOutside(mouseX, mouseY, guiLeft, guiTop, mouseButton);
    }
}
