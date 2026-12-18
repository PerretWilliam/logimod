package fr.perret.logimod.chest;

import fr.perret.logimod.material.Material;
import fr.perret.logimod.module.ModuleSlot;
import fr.perret.logimod.registry.ModMenus;
import fr.perret.logimod.registry.ModTags;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Shows one page of a chest (up to 54 slots, 108 for a double chest), its module slots and the player inventory.
 *
 * <p>The server maps the visible slots to the current page; the client only sees the visible slots and learns the page,
 * the inventory size and the module slot count through {@link ContainerData}. Changing page is a menu button click, so
 * no custom packet is needed. The size of the grid is fixed per menu type ({@link ModMenus#chest(int, int)}), as for vanilla
 * chests, because slot positions must be known when the client creates the menu.
 */
public class ChestMenu extends AbstractContainerMenu {
    public static final int PREVIOUS_PAGE_BUTTON = 0;
    public static final int NEXT_PAGE_BUTTON = 1;

    /** Both halves of a double chest bring their modules. */
    private static final int MAX_MODULE_SLOTS = 2 * Material.MAX_MODULE_SLOTS;

    private static final int PAGE = 0;
    private static final int SIZE = 1;
    private static final int MODULE_SLOTS = 2;

    private final int columns;
    private final int rows;
    private final Container page;
    private final Container modules;
    private final ContainerData data;
    private final @Nullable ChestBlockEntity chest;

    private ChestMenu(
            int containerId,
            Inventory inventory,
            int columns,
            int rows,
            Container page,
            Container modules,
            ContainerData data,
            @Nullable ChestBlockEntity chest) {
        super(ModMenus.chest(columns, rows), containerId);
        this.columns = columns;
        this.rows = rows;
        this.page = page;
        this.modules = modules;
        this.data = data;
        this.chest = chest;
        page.startOpen(inventory.player);

        for (int row = 0; row < rows; row++) {
            for (int column = 0; column < columns; column++) {
                addSlot(new PageSlot(page, column + row * columns, 8 + column * 18, 18 + row * 18));
            }
        }
        for (int i = 0; i < MAX_MODULE_SLOTS; i++) {
            addSlot(new ModuleSlot(modules, i, this::moduleSlots, stack -> stack.is(ModTags.CHEST_MODULES)));
        }
        int inventoryX = inventoryX();
        int inventoryY = 18 + rows * 18 + 13;
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(new Slot(inventory, column + row * 9 + 9, inventoryX + column * 18, inventoryY + row * 18));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlot(new Slot(inventory, column, inventoryX + column * 18, inventoryY + 58));
        }
        addDataSlots(data);
    }

    public static ChestMenu client(int columns, int rows, int containerId, Inventory inventory) {
        return new ChestMenu(
                containerId,
                inventory,
                columns,
                rows,
                new SimpleContainer(rows * columns),
                new SimpleContainer(MAX_MODULE_SLOTS),
                new SimpleContainerData(3),
                null);
    }

    public static ChestMenu server(int containerId, Inventory inventory, ChestBlockEntity chest) {
        var page = new PageContainer(chest);
        Container modules = chest.allModules();
        ContainerData data = new ContainerData() {
            @Override
            public int get(int index) {
                return switch (index) {
                    case PAGE -> page.page;
                    case SIZE -> chest.getContainerSize();
                    default -> modules.getContainerSize();
                };
            }

            @Override
            public void set(int index, int value) {}

            @Override
            public int getCount() {
                return 3;
            }
        };
        int rows = ChestPages.rows(chest.getContainerSize(), page.columns);
        return new ChestMenu(containerId, inventory, page.columns, rows, page, modules, data, chest);
    }

    public boolean isFor(ChestBlockEntity chest) {
        return page instanceof PageContainer pages && (pages.chest == chest || pages.partner == chest);
    }

    public int columns() {
        return columns;
    }

    /** The player inventory is centered under the grid. */
    public int inventoryX() {
        return 8 + (columns - 9) * 9;
    }

    public int rows() {
        return rows;
    }

    public int page() {
        return data.get(PAGE);
    }

    public int pageCount() {
        return ChestPages.pageCount(data.get(SIZE), columns);
    }

    public int moduleSlots() {
        return data.get(MODULE_SLOTS);
    }

    public int pageSlots() {
        return rows * columns;
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (!(page instanceof PageContainer pages)) {
            return false;
        }
        int target = pages.page + (id == NEXT_PAGE_BUTTON ? 1 : -1);
        pages.page = ChestPages.clampPage(target, pages.chest.getContainerSize(), columns);
        return true;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        int playerStart = pageSlots() + MAX_MODULE_SLOTS;
        if (index < playerStart) {
            if (!moveItemStackTo(stack, playerStart, slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else {
            if (stack.is(ModTags.CHEST_MODULES)) {
                moveItemStackTo(stack, pageSlots(), playerStart, false);
            }
            if (chest != null) {
                insertIntoChest(stack);
            } else {
                // Client prediction: the server inserts into every page and syncs the result.
                moveItemStackTo(stack, 0, pageSlots(), false);
            }
            if (stack.getCount() == original.getCount()) {
                return ItemStack.EMPTY;
            }
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return original;
    }

    /** Shift-click from the player: fills existing stacks, then empty slots, on every page. */
    private void insertIntoChest(ItemStack stack) {
        for (int pass = 0; pass < 2 && !stack.isEmpty(); pass++) {
            boolean emptySlots = pass == 1;
            for (int i = 0; i < chest.getContainerSize() && !stack.isEmpty(); i++) {
                ItemStack target = chest.getItem(i);
                if (emptySlots != target.isEmpty()
                        || (!emptySlots && !ItemStack.isSameItemSameComponents(target, stack))) {
                    continue;
                }
                int max = Math.min(chest.getMaxStackSize(stack), stack.getMaxStackSize());
                int moved = Math.min(stack.getCount(), max - target.getCount());
                if (moved <= 0) {
                    continue;
                }
                if (emptySlots) {
                    chest.setItem(i, stack.split(moved));
                } else {
                    target.grow(moved);
                    stack.shrink(moved);
                    chest.setChanged();
                }
            }
        }
    }

    @Override
    public boolean stillValid(Player player) {
        return page.stillValid(player);
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        page.stopOpen(player);
    }

    private class PageSlot extends Slot {
        PageSlot(Container container, int slot, int x, int y) {
            super(container, slot, x, y);
        }

        @Override
        public boolean isActive() {
            return ChestPages.inventorySlot(page(), getContainerSlot(), data.get(SIZE), columns) >= 0;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return isActive();
        }
    }

    /** Server view of the current page of the chest: see {@link ChestPages#inventorySlot}. */
    private static final class PageContainer implements Container {
        private final ChestBlockEntity chest;
        /** The other half when the menu opened. */
        private final @Nullable ChestBlockEntity partner;

        private final int columns;
        private int page;

        PageContainer(ChestBlockEntity chest) {
            this.chest = chest;
            this.partner = chest.partner();
            this.columns = ChestPages.columns(chest.getContainerSize(), partner != null);
        }

        private int slot(int visibleSlot) {
            return ChestPages.inventorySlot(page, visibleSlot, chest.getContainerSize(), columns);
        }

        @Override
        public int getContainerSize() {
            return ChestPages.rows(chest.getContainerSize(), columns) * columns;
        }

        @Override
        public boolean isEmpty() {
            for (int i = 0; i < getContainerSize(); i++) {
                if (!getItem(i).isEmpty()) {
                    return false;
                }
            }
            return true;
        }

        @Override
        public ItemStack getItem(int visibleSlot) {
            int slot = slot(visibleSlot);
            return slot < 0 ? ItemStack.EMPTY : chest.getItem(slot);
        }

        @Override
        public ItemStack removeItem(int visibleSlot, int amount) {
            int slot = slot(visibleSlot);
            return slot < 0 ? ItemStack.EMPTY : chest.removeItem(slot, amount);
        }

        @Override
        public ItemStack removeItemNoUpdate(int visibleSlot) {
            int slot = slot(visibleSlot);
            return slot < 0 ? ItemStack.EMPTY : chest.removeItemNoUpdate(slot);
        }

        @Override
        public void setItem(int visibleSlot, ItemStack stack) {
            int slot = slot(visibleSlot);
            if (slot >= 0) {
                chest.setItem(slot, stack);
            }
        }

        @Override
        public int getMaxStackSize() {
            return chest.getMaxStackSize();
        }

        @Override
        public void setChanged() {
            chest.setChanged();
        }

        /** Closes when the chest gains or loses a half: its slots are no longer the ones of this menu. */
        @Override
        public boolean stillValid(Player player) {
            return chest.partner() == partner && chest.stillValid(player);
        }

        @Override
        public void startOpen(Player player) {
            chest.startOpen(player);
            if (partner != null) {
                partner.startOpen(player);
            }
        }

        @Override
        public void stopOpen(Player player) {
            chest.stopOpen(player);
            if (partner != null) {
                partner.stopOpen(player);
            }
        }

        @Override
        public void clearContent() {}
    }
}
