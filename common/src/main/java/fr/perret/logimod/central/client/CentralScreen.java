package fr.perret.logimod.central.client;

import fr.perret.logimod.central.CentralMenu;
import fr.perret.logimod.central.CentralText;
import fr.perret.logimod.material.Material;
import fr.perret.logimod.module.client.ContainerWindow;
import fr.perret.logimod.module.client.ModulePanel;
import fr.perret.logimod.network.CentralActionPayload;
import fr.perret.logimod.network.CentralUpdatePayload;
import fr.perret.logimod.registry.ModComponents;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/**
 * The items of the network with a search, sorted by the client, and the list of its inventories on the right. With the
 * monitor module, a button shows the furnaces instead of the items.
 */
public class CentralScreen extends AbstractContainerScreen<CentralMenu> {
    private static final ResourceLocation LIT = ResourceLocation.withDefaultNamespace("container/furnace/lit_progress");
    private static final ResourceLocation ARROW =
            ResourceLocation.withDefaultNamespace("container/furnace/burn_progress");
    private static final ResourceLocation FURNACE =
            ResourceLocation.withDefaultNamespace("textures/gui/container/furnace.png");

    private static final int SLOT = 18;
    private static final int GRID_X = 8;
    private static final int GRID_Y = 18;
    private static final int GRID_WIDTH = CentralMenu.COLUMNS * SLOT;
    private static final int GRID_HEIGHT = CentralMenu.ROWS * SLOT;

    private static final int PANEL_GAP = 2;
    private static final int PANEL_WIDTH = 98;
    private static final int PANEL_BORDER = 5;
    private static final int PANEL_HEADER = 18;
    private static final int PANEL_ROWS = 11;

    private static final float MIN_TEXT_SCALE = 0.55F;
    private static final int TEXT = 0x404040;
    private static final int SELECTED = 0xFF9FB4C8;
    private static final int HOVERED = 0x40FFFFFF;

    private enum Sort {
        COUNT("#"),
        NAME("A"),
        MOD("@");

        private final String label;

        Sort(String label) {
            this.label = label;
        }

        private Component description() {
            return Component.translatable("screen.logimod.central.sort." + name().toLowerCase(Locale.ROOT));
        }
    }

    /** Kept from one screen to the next. */
    private static Sort sort = Sort.COUNT;

    private EditBox search;
    private Button sortButton;
    private Button viewButton;
    private boolean showFurnaces;

    private List<CentralMenu.Entry> shown = List.of();
    private final Map<CentralMenu.Entry, String> names = new HashMap<>();
    private int shownVersion = -1;

    private int scroll;
    private int panelScroll;
    private boolean dragging;

    public CentralScreen(CentralMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = ContainerWindow.width(true);
        imageHeight = ContainerWindow.height(CentralMenu.ROWS);
        inventoryLabelY = imageHeight - 94;
    }

    @Override
    protected void init() {
        super.init();
        // Centers the window with the tab on its left and the panel on its right.
        leftPos = Math.max(
                ModulePanel.WIDTH,
                (width - imageWidth - PANEL_GAP - PANEL_WIDTH - ModulePanel.WIDTH) / 2 + ModulePanel.WIDTH);
        Component hint = Component.translatable("screen.logimod.central.search");
        // Keeps the text when the window is resized.
        search = new EditBox(font, leftPos + GRID_X + 2, topPos + 6, 140, 9, search, hint);
        search.setHint(hint.copy().withStyle(ChatFormatting.DARK_GRAY));
        search.setBordered(false);
        search.setMaxLength(50);
        search.setResponder(text -> {
            scroll = 0;
            shownVersion = -1;
        });
        addRenderableWidget(search);
        sortButton = addRenderableWidget(Button.builder(Component.literal(sort.label), button -> {
                    sort = Sort.values()[(sort.ordinal() + 1) % Sort.values().length];
                    shownVersion = -1;
                    updateButtons();
                })
                .bounds(leftPos + 155, topPos + 3, 14, 14)
                .build());
        viewButton = addRenderableWidget(Button.builder(CommonComponents.EMPTY, button -> {
                    showFurnaces = !showFurnaces;
                    scroll = 0;
                    updateButtons();
                })
                .bounds(leftPos + 173, topPos + 3, 14, 14)
                .build());
        updateButtons();
    }

    private void updateButtons() {
        sortButton.setMessage(Component.literal(sort.label));
        sortButton.setTooltip(Tooltip.create(sort.description()));
        viewButton.setTooltip(Tooltip.create(
                Component.translatable("screen.logimod.central." + (showFurnaces ? "items" : "furnaces"))));
    }

    @Override
    protected void containerTick() {
        viewButton.visible = menu.hasFurnaceMonitor();
        if (showFurnaces && !viewButton.visible) {
            showFurnaces = false;
            scroll = 0;
            updateButtons();
        }
    }

    /** With shift held the items keep their place, so that a series of clicks does not take the wrong one. */
    private void refresh() {
        if (shownVersion < 0 || shownVersion != menu.version() && !hasShiftDown()) {
            shownVersion = menu.version();
            String text = CentralText.normalize(search.getValue());
            names.keySet().retainAll(new HashSet<>(menu.entries()));
            List<CentralMenu.Entry> entries = new ArrayList<>();
            for (var entry : menu.entries()) {
                if (CentralText.matches(text, name(entry), mod(entry))) {
                    entries.add(entry);
                }
            }
            Comparator<CentralMenu.Entry> byName =
                    Comparator.comparing(this::name).thenComparingInt(entry -> entry.id);
            entries.sort(
                    switch (sort) {
                        case COUNT ->
                            Comparator.comparingLong(CentralMenu.Entry::count)
                                    .reversed()
                                    .thenComparing(byName);
                        case NAME -> byName;
                        case MOD -> Comparator.comparing(CentralScreen::mod).thenComparing(byName);
                    });
            shown = entries;
        }
        scroll = Math.clamp(scroll, 0, maxScroll());
        panelScroll = Math.clamp(panelScroll, 0, maxPanelScroll());
    }

    private String name(CentralMenu.Entry entry) {
        return names.computeIfAbsent(
                entry, key -> CentralText.normalize(key.stack.getHoverName().getString()));
    }

    private static String mod(CentralMenu.Entry entry) {
        return BuiltInRegistries.ITEM.getKey(entry.stack.getItem()).getNamespace();
    }

    private int maxScroll() {
        int rows = showFurnaces ? menu.furnaces().size() : Math.ceilDiv(shown.size(), CentralMenu.COLUMNS);
        return Math.max(0, rows - CentralMenu.ROWS);
    }

    /** The first row of the panel shows every inventory. */
    private int panelSize() {
        return menu.inventories().sources().size() + 1;
    }

    private int maxPanelScroll() {
        return Math.max(0, panelSize() - PANEL_ROWS);
    }

    private int panelLeft() {
        return leftPos + imageWidth + PANEL_GAP;
    }

    private boolean isOverGrid(double mouseX, double mouseY) {
        return isHovering(GRID_X, GRID_Y, GRID_WIDTH - 2, GRID_HEIGHT - 2, mouseX, mouseY);
    }

    private boolean isOverPanel(double mouseX, double mouseY) {
        return mouseX >= panelLeft()
                && mouseX < panelLeft() + PANEL_WIDTH
                && mouseY >= topPos
                && mouseY < topPos + imageHeight;
    }

    private CentralMenu.@Nullable Entry entryAt(double mouseX, double mouseY) {
        if (showFurnaces || !isOverGrid(mouseX, mouseY)) {
            return null;
        }
        int column = (int) (mouseX - leftPos - GRID_X + 1) / SLOT;
        int row = (int) (mouseY - topPos - GRID_Y + 1) / SLOT;
        int index = (row + scroll) * CentralMenu.COLUMNS + column;
        return index < shown.size() ? shown.get(index) : null;
    }

    private CentralUpdatePayload.@Nullable Furnace furnaceAt(double mouseX, double mouseY) {
        if (!showFurnaces || !isOverGrid(mouseX, mouseY)) {
            return null;
        }
        int index = (int) (mouseY - topPos - GRID_Y + 1) / SLOT + scroll;
        return index < menu.furnaces().size() ? menu.furnaces().get(index) : null;
    }

    /** Row of the panel under the mouse, scroll included, or -1. */
    private int panelRowAt(double mouseX, double mouseY) {
        double y = mouseY - topPos - PANEL_HEADER;
        if (!isOverPanel(mouseX, mouseY) || y < 0 || y >= PANEL_ROWS * SLOT) {
            return -1;
        }
        int row = (int) y / SLOT + panelScroll;
        return row < panelSize() ? row : -1;
    }

    private void send(CentralActionPayload.Action action, int target) {
        minecraft
                .getConnection()
                .send(new ServerboundCustomPayloadPacket(new CentralActionPayload(menu.containerId, action, target)));
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!search.isMouseOver(mouseX, mouseY)) {
            setFocused(null);
        }
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT
                && ContainerWindow.isOverScrollBar(mouseX - leftPos, mouseY - topPos, CentralMenu.ROWS)) {
            dragging = true;
            scroll = ContainerWindow.scrollAt(mouseY - topPos, CentralMenu.ROWS, maxScroll());
            return true;
        }
        int panelRow = panelRowAt(mouseX, mouseY);
        if (panelRow >= 0) {
            send(CentralActionPayload.Action.SELECT, panelRow - 1);
            scroll = 0;
            return true;
        }
        if (!showFurnaces
                && isOverGrid(mouseX, mouseY)
                && (button == GLFW.GLFW_MOUSE_BUTTON_LEFT || button == GLFW.GLFW_MOUSE_BUTTON_RIGHT)) {
            clickGrid(entryAt(mouseX, mouseY), button == GLFW.GLFW_MOUSE_BUTTON_RIGHT);
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private void clickGrid(CentralMenu.@Nullable Entry entry, boolean right) {
        if (!menu.getCarried().isEmpty()) {
            send(right ? CentralActionPayload.Action.INSERT_ONE : CentralActionPayload.Action.INSERT, -1);
        } else if (entry != null) {
            CentralActionPayload.Action action = hasShiftDown()
                    ? CentralActionPayload.Action.TAKE_TO_INVENTORY
                    : right ? CentralActionPayload.Action.TAKE_HALF : CentralActionPayload.Action.TAKE;
            send(action, entry.id);
        }
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (dragging) {
            scroll = Math.clamp(
                    ContainerWindow.scrollAt(mouseY - topPos, CentralMenu.ROWS, maxScroll()), 0, maxScroll());
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        dragging = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int step = (int) Math.signum(scrollY);
        if (isOverPanel(mouseX, mouseY)) {
            panelScroll = Math.clamp(panelScroll - step, 0, maxPanelScroll());
        } else {
            scroll = Math.clamp(scroll - step, 0, maxScroll());
        }
        return true;
    }

    /** While the search is focused, letters are text: only escape still closes the screen. */
    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_PAGE_UP || keyCode == GLFW.GLFW_KEY_PAGE_DOWN) {
            int step = keyCode == GLFW.GLFW_KEY_PAGE_UP ? -CentralMenu.ROWS : CentralMenu.ROWS;
            scroll = Math.clamp(scroll + step, 0, maxScroll());
            return true;
        }
        if (search.isFocused() && keyCode != GLFW.GLFW_KEY_ESCAPE) {
            search.keyPressed(keyCode, scanCode, modifiers);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        refresh();
        super.render(graphics, mouseX, mouseY, partialTick);
        if (viewButton.visible) {
            var pose = graphics.pose();
            pose.pushPose();
            pose.translate(viewButton.getX() + 1, viewButton.getY() + 1, 0);
            pose.scale(0.75F, 0.75F, 1.0F);
            graphics.renderItem(new ItemStack(showFurnaces ? Items.CHEST : Items.FURNACE), 0, 0);
            pose.popPose();
        }
        renderTooltip(graphics, mouseX, mouseY);
        if (menu.getCarried().isEmpty()) {
            renderGridTooltip(graphics, mouseX, mouseY);
        }
    }

    private void renderGridTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        CentralMenu.Entry entry = entryAt(mouseX, mouseY);
        if (entry != null) {
            List<Component> lines = new ArrayList<>(getTooltipFromContainerItem(entry.stack));
            lines.add(gray("count", String.format("%,d", entry.count())));
            graphics.renderTooltip(font, lines, entry.stack.getTooltipImage(), mouseX, mouseY);
            return;
        }
        CentralUpdatePayload.Furnace furnace = furnaceAt(mouseX, mouseY);
        if (furnace != null) {
            List<Component> lines = describe(furnace.source());
            lines.add(gray("progress", furnace.progress()));
            lines.add(gray("burn", furnace.burn()));
            graphics.renderComponentTooltip(font, lines, mouseX, mouseY);
            return;
        }
        int row = panelRowAt(mouseX, mouseY);
        if (row > 0) {
            graphics.renderComponentTooltip(
                    font, describe(menu.inventories().sources().get(row - 1)), mouseX, mouseY);
        } else if (menu.inventories().full() && isOverPanel(mouseX, mouseY) && mouseY < topPos + PANEL_HEADER) {
            graphics.renderTooltip(font, Component.translatable("tooltip.logimod.central.full"), mouseX, mouseY);
        }
    }

    private static Component gray(String key, Object... args) {
        return Component.translatable("tooltip.logimod.central." + key, args).withStyle(ChatFormatting.GRAY);
    }

    /** Several chests may have the same name: the position tells them apart. */
    private static List<Component> describe(CentralUpdatePayload.Source source) {
        var pos = source.pos();
        return new ArrayList<>(List.of(source.name(), gray("position", pos.getX(), pos.getY(), pos.getZ())));
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        // The search takes the place of the title.
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, TEXT, false);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        ContainerWindow.render(graphics, leftPos, topPos, CentralMenu.ROWS, true);
        ContainerWindow.renderScrollBar(graphics, leftPos, topPos, CentralMenu.ROWS, scroll, maxScroll());
        ModulePanel.render(
                graphics, ContainerWindow.TEXTURE, ContainerWindow.TEXTURE_HEIGHT, leftPos, topPos, menu.moduleSlots());
        graphics.fill(leftPos + 7, topPos + 3, leftPos + 153, topPos + 16, 0xFF373737);
        graphics.fill(leftPos + 8, topPos + 4, leftPos + 153, topPos + 16, 0xFFFFFFFF);
        graphics.fill(leftPos + 8, topPos + 4, leftPos + 152, topPos + 15, 0xFF000000);
        if (showFurnaces) {
            renderFurnaces(graphics, mouseX, mouseY);
        } else {
            renderEntries(graphics, mouseX, mouseY);
        }
        renderPanel(graphics, mouseX, mouseY);
    }

    private void renderEntries(GuiGraphics graphics, int mouseX, int mouseY) {
        int first = scroll * CentralMenu.COLUMNS;
        int last = Math.min(shown.size(), first + CentralMenu.ROWS * CentralMenu.COLUMNS);
        for (int i = first; i < last; i++) {
            var entry = shown.get(i);
            int x = leftPos + GRID_X + (i - first) % CentralMenu.COLUMNS * SLOT;
            int y = topPos + GRID_Y + (i - first) / CentralMenu.COLUMNS * SLOT;
            graphics.renderFakeItem(entry.stack, x, y);
            graphics.renderItemDecorations(font, entry.stack, x, y, "");
            renderAmount(graphics, entry.count(), x, y);
        }
        if (menu.inventories().limit() > 0 && menu.inventories().sources().isEmpty()) {
            renderMessage(graphics, "empty");
        }
        if (isOverGrid(mouseX, mouseY)) {
            int x = (mouseX - leftPos - GRID_X + 1) / SLOT * SLOT + leftPos + GRID_X;
            int y = (mouseY - topPos - GRID_Y + 1) / SLOT * SLOT + topPos + GRID_Y;
            renderSlotHighlight(graphics, x, y, 0);
        }
    }

    /** Like the count of a stack, but shrunk to fit in the slot. */
    private void renderAmount(GuiGraphics graphics, long count, int x, int y) {
        if (count == 1) {
            return;
        }
        String text = CentralText.amount(count);
        float scale = Math.min(1.0F, 16.0F / font.width(text));
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(x + 17 - font.width(text) * scale, y + 17 - 8 * scale, 200.0F);
        pose.scale(scale, scale, 1.0F);
        graphics.drawString(font, text, 0, 0, count == 0 ? 0xFF5555 : 0xFFFFFF, true);
        pose.popPose();
    }

    private void renderMessage(GuiGraphics graphics, String key) {
        Component text = Component.translatable("screen.logimod.central." + key);
        int x = leftPos + GRID_X + (GRID_WIDTH - font.width(text)) / 2;
        int y = topPos + GRID_Y + GRID_HEIGHT / 2 - 5;
        graphics.fill(x - 4, y - 4, x + font.width(text) + 4, y + 12, 0xC0000000);
        graphics.drawString(font, text, x, y, 0xFFFFFF, false);
    }

    /** One furnace per row: its name, then input, flame, arrow and result as in its own screen. */
    private void renderFurnaces(GuiGraphics graphics, int mouseX, int mouseY) {
        int left = leftPos + GRID_X;
        graphics.fill(
                left - 1, topPos + GRID_Y - 1, left + GRID_WIDTH - 1, topPos + GRID_Y + GRID_HEIGHT - 1, 0xFFC6C6C6);
        var furnaces = menu.furnaces();
        for (int row = 0; row < CentralMenu.ROWS && row + scroll < furnaces.size(); row++) {
            var furnace = furnaces.get(row + scroll);
            int y = topPos + GRID_Y + row * SLOT;
            graphics.renderFakeItem(icon(furnace.source()), left, y);
            drawFitted(graphics, furnace.source().name(), left + 19, y + 8, 46);
            renderStack(graphics, furnace.input(), left + 67, y);
            renderStack(graphics, furnace.fuel(), left + 85, y);
            // Same sprites as the vanilla furnace, over their empty shapes in its texture.
            graphics.blit(FURNACE, left + 102, y + 1, 56, 36, 14, 14);
            int flame = (furnace.burn() * 13 + 99) / 100;
            if (flame > 0) {
                graphics.blitSprite(LIT, 14, 14, 0, 14 - flame - 1, left + 102, y + 14 - flame, 14, flame + 1);
            }
            graphics.blit(FURNACE, left + 118, y, 79, 34, 24, 17);
            graphics.blitSprite(ARROW, 24, 16, 0, 0, left + 118, y, furnace.progress() * 24 / 100, 16);
            renderStack(graphics, furnace.result(), left + 144, y);
        }
        if (furnaces.isEmpty()) {
            renderMessage(graphics, "no_furnace");
        }
    }

    private void renderStack(GuiGraphics graphics, ItemStack stack, int x, int y) {
        graphics.blit(ContainerWindow.TEXTURE, x - 1, y - 1, 7, 17, SLOT, SLOT);
        graphics.renderFakeItem(stack, x, y);
        graphics.renderItemDecorations(font, stack, x, y);
    }

    private void renderPanel(GuiGraphics graphics, int mouseX, int mouseY) {
        var inventories = menu.inventories();
        int left = panelLeft();
        ContainerWindow.renderPanel(graphics, left, topPos, PANEL_WIDTH, imageHeight);
        graphics.drawString(
                font,
                Component.translatable(
                        "screen.logimod.central.network", inventories.sources().size(), inventories.limit()),
                left + PANEL_BORDER + 1,
                topPos + 6,
                inventories.full() ? 0xB02020 : TEXT,
                false);
        int hovered = panelRowAt(mouseX, mouseY);
        int rowLeft = left + PANEL_BORDER;
        int rowRight = left + PANEL_WIDTH - PANEL_BORDER - (maxPanelScroll() > 0 ? 4 : 0);
        for (int i = 0; i < PANEL_ROWS && i + panelScroll < panelSize(); i++) {
            int row = i + panelScroll;
            int y = topPos + PANEL_HEADER + i * SLOT;
            if (row - 1 == inventories.selected()) {
                graphics.fill(rowLeft, y, rowRight, y + SLOT - 1, SELECTED);
            }
            if (row == hovered) {
                graphics.fill(rowLeft, y, rowRight, y + SLOT - 1, HOVERED);
            }
            Component name = Component.translatable("screen.logimod.central.all");
            int textX = rowLeft + 5;
            if (row > 0) {
                var source = inventories.sources().get(row - 1);
                name = source.name();
                textX = rowLeft + 22;
                graphics.fill(rowLeft, y, rowLeft + 3, y + SLOT - 1, 0xFF000000 | color(source));
                graphics.renderFakeItem(icon(source), rowLeft + 4, y);
            }
            drawFitted(graphics, name, textX, y + 9, rowRight - textX);
        }
        if (maxPanelScroll() > 0) {
            int height = PANEL_ROWS * SLOT - 1;
            int bar = Math.max(8, height * PANEL_ROWS / panelSize());
            int y = topPos + PANEL_HEADER + (height - bar) * panelScroll / maxPanelScroll();
            graphics.fill(
                    rowRight + 1, topPos + PANEL_HEADER, rowRight + 4, topPos + PANEL_HEADER + height, 0xFF8B8B8B);
            graphics.fill(rowRight + 1, y, rowRight + 4, y + bar, 0xFF373737);
        }
    }

    /** Shrinks a name before cutting it: its end often tells the material. */
    private void drawFitted(GuiGraphics graphics, Component name, int x, int centerY, int maxWidth) {
        String text = name.getString();
        float scale = Math.clamp((float) maxWidth / Math.max(1, font.width(text)), MIN_TEXT_SCALE, 1.0F);
        int available = (int) (maxWidth / scale);
        if (font.width(text) > available + 1) {
            text = font.plainSubstrByWidth(text, available - font.width("…")) + "…";
        }
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(x, centerY - 4 * scale, 0.0F);
        pose.scale(scale, scale, 1.0F);
        graphics.drawString(font, text, 0, 0, TEXT, false);
        pose.popPose();
    }

    private static ItemStack icon(CentralUpdatePayload.Source source) {
        ItemStack stack = new ItemStack(source.item());
        source.material().ifPresent(material -> stack.set(ModComponents.MATERIAL, material));
        return stack;
    }

    private int color(CentralUpdatePayload.Source source) {
        return source.material()
                .flatMap(material -> Material.resolve(minecraft.level.registryAccess(), material))
                .map(Material::color)
                .orElse(0x8B8B8B);
    }

    /** The module tab and the panel lie outside the window: a click there is not a click outside the screen. */
    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int guiLeft, int guiTop, int mouseButton) {
        return !ModulePanel.contains(mouseX - guiLeft, mouseY - guiTop, menu.moduleSlots())
                && !isOverPanel(mouseX, mouseY)
                && super.hasClickedOutside(mouseX, mouseY, guiLeft, guiTop, mouseButton);
    }
}
