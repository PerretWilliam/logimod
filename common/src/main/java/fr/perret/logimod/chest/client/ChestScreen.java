package fr.perret.logimod.chest.client;

import fr.perret.logimod.chest.ChestMenu;
import fr.perret.logimod.chest.ChestRows;
import fr.perret.logimod.module.client.ModulePanel;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import org.lwjgl.glfw.GLFW;

/**
 * Vanilla chest look, with a module tab on the left. Above 6 rows, the window is a bit wider to hold the scroll bar of
 * the creative inventory: mouse wheel, drag, or page up and down.
 */
public class ChestScreen extends AbstractContainerScreen<ChestMenu> {
    private static final ResourceLocation BACKGROUND =
            ResourceLocation.withDefaultNamespace("textures/gui/container/generic_54.png");
    private static final ResourceLocation SCROLLER =
            ResourceLocation.withDefaultNamespace("container/creative_inventory/scroller");

    private static final int SLOT = 18;
    /** Right border of the window in the texture, after the last slot. */
    private static final int BORDER = 7;

    private static final int GRID_RIGHT = BORDER + ChestRows.COLUMNS * SLOT;
    private static final int GRID_TOP = 17;
    /** A column of the texture with nothing but the background and the horizontal borders. */
    private static final int PLAIN = 5;

    private static final int SCROLL_AREA = 18;
    private static final int TRACK_X = GRID_RIGHT + 4;
    private static final int TRACK_WIDTH = 14;
    private static final int SCROLLER_WIDTH = 12;
    private static final int SCROLLER_HEIGHT = 15;

    /** First row asked to the server, ahead of the one of the menu until it answers. */
    private int scroll;

    private boolean dragging;

    public ChestScreen(ChestMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = GRID_RIGHT + BORDER + (menu.scrolls() ? SCROLL_AREA : 0);
        imageHeight = 114 + menu.rows() * SLOT;
        inventoryLabelY = imageHeight - 94;
    }

    private void scrollTo(int row) {
        int target = Math.clamp(row, 0, menu.maxScroll());
        if (target != scroll) {
            scroll = target;
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, target);
        }
    }

    private int trackHeight() {
        return menu.rows() * SLOT;
    }

    private void scrollToMouse(double mouseY) {
        double top = topPos + GRID_TOP + 1 + SCROLLER_HEIGHT / 2.0;
        double position = (mouseY - top) / (trackHeight() - 2 - SCROLLER_HEIGHT);
        scrollTo((int) Math.round(position * menu.maxScroll()));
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
                && isHovering(TRACK_X, GRID_TOP, TRACK_WIDTH, trackHeight(), mouseX, mouseY)) {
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
        int gridHeight = menu.rows() * SLOT + GRID_TOP;
        renderSection(graphics, topPos, 0, gridHeight);
        renderSection(graphics, topPos + gridHeight, 126, 96);
        if (menu.scrolls()) {
            renderScrollBar(graphics);
        }
        ModulePanel.render(graphics, BACKGROUND, 222, leftPos, topPos, menu.moduleSlots());
    }

    /** A horizontal band of the window, with plain background between the slots and the right border if it is wider. */
    private void renderSection(GuiGraphics graphics, int y, int v, int height) {
        int border = imageWidth - BORDER;
        graphics.blit(BACKGROUND, leftPos, y, 0, v, GRID_RIGHT, height);
        if (border > GRID_RIGHT) {
            graphics.blit(
                    BACKGROUND, leftPos + GRID_RIGHT, y, border - GRID_RIGHT, height, PLAIN, v, 1, height, 256, 256);
        }
        graphics.blit(BACKGROUND, leftPos + border, y, GRID_RIGHT, v, BORDER, height);
    }

    private void renderScrollBar(GuiGraphics graphics) {
        int x = leftPos + TRACK_X;
        int y = topPos + GRID_TOP;
        int height = trackHeight();
        // The track is a slot of the texture, stretched: its first 13 columns, then its right edge.
        renderTrack(graphics, x, y, height, BORDER, TRACK_WIDTH - 1);
        renderTrack(graphics, x + TRACK_WIDTH - 1, y, height, BORDER + SLOT - 1, 1);
        int range = height - 2 - SCROLLER_HEIGHT;
        int offset = menu.maxScroll() == 0 ? 0 : range * scroll / menu.maxScroll();
        graphics.blitSprite(SCROLLER, x + 1, y + 1 + offset, SCROLLER_WIDTH, SCROLLER_HEIGHT);
    }

    private static void renderTrack(GuiGraphics graphics, int x, int y, int height, int u, int width) {
        graphics.blit(BACKGROUND, x, y, u, GRID_TOP, width, 1);
        graphics.blit(BACKGROUND, x, y + 1, width, height - 2, u, GRID_TOP + 1, width, 1, 256, 256);
        graphics.blit(BACKGROUND, x, y + height - 1, u, GRID_TOP + SLOT - 1, width, 1);
    }

    /** The module panel lies outside the vanilla frame: a click there is not a click outside the screen. */
    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int guiLeft, int guiTop, int mouseButton) {
        return !ModulePanel.contains(mouseX - guiLeft, mouseY - guiTop, menu.moduleSlots())
                && super.hasClickedOutside(mouseX, mouseY, guiLeft, guiTop, mouseButton);
    }
}
