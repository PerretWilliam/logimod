package fr.perret.logimod.chest;

import fr.perret.logimod.material.Material;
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
 * Shows one page of a chest (up to 54 slots), its module slots and the player inventory.
 *
 * <p>The server maps the visible slots to the current page; the client only sees the visible slots and learns the page,
 * the inventory size and the module slot count through {@link ContainerData}. Changing page is a menu button click, so
 * no custom packet is needed. The number of rows is fixed per menu type ({@link ModMenus#chest(int)}), as for vanilla
 * chests, because slot positions must be known when the client creates the menu.
 */
public class ChestMenu extends AbstractContainerMenu {
    public static final int PREVIOUS_PAGE_BUTTON = 0;
    public static final int NEXT_PAGE_BUTTON = 1;
    public static final int MODULE_SLOT_X = 181;

    private static final int PAGE = 0;
    private static final int SIZE = 1;
    private static final int MODULE_SLOTS = 2;

    private final int rows;
    private final Container page;
    private final Container modules;
    private final ContainerData data;
    private final @Nullable ChestBlockEntity chest;

    private ChestMenu(
            int containerId,
            Inventory inventory,
            int rows,
            Container page,
            Container modules,
            ContainerData data,
            @Nullable ChestBlockEntity chest) {
        super(ModMenus.chest(rows), containerId);
        this.rows = rows;
        this.page = page;
        this.modules = modules;
        this.data = data;
        this.chest = chest;
        page.startOpen(inventory.player);

        for (int row = 0; row < rows; row++) {
            for (int column = 0; column < ChestPages.COLUMNS; column++) {
                addSlot(new PageSlot(page, column + row * ChestPages.COLUMNS, 8 + column * 18, 18 + row * 18));
            }
        }
        for (int i = 0; i < Material.Chest.MAX_MODULE_SLOTS; i++) {
            addSlot(new ModuleSlot(modules, i, MODULE_SLOT_X, 18 + i * 18));
        }
        int inventoryY = 18 + rows * 18 + 13;
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(new Slot(inventory, column + row * 9 + 9, 8 + column * 18, inventoryY + row * 18));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlot(new Slot(inventory, column, 8 + column * 18, inventoryY + 58));
        }
        addDataSlots(data);
    }

    public static ChestMenu client(int rows, int containerId, Inventory inventory) {
        return new ChestMenu(
                containerId,
                inventory,
                rows,
                new SimpleContainer(rows * ChestPages.COLUMNS),
                new SimpleContainer(Material.Chest.MAX_MODULE_SLOTS),
                new SimpleContainerData(3),
                null);
    }

    public static ChestMenu server(int containerId, Inventory inventory, ChestBlockEntity chest) {
        var page = new PageContainer(chest);
        ContainerData data = new ContainerData() {
            @Override
            public int get(int index) {
                return switch (index) {
                    case PAGE -> page.page;
                    case SIZE -> chest.getContainerSize();
                    default -> chest.modules().getContainerSize();
                };
            }

            @Override
            public void set(int index, int value) {}

            @Override
            public int getCount() {
                return 3;
            }
        };
        int rows = ChestPages.rows(chest.getContainerSize());
        return new ChestMenu(containerId, inventory, rows, page, chest.modules(), data, chest);
    }

    public boolean isFor(ChestBlockEntity chest) {
        return this.chest == chest;
    }

    public int rows() {
        return rows;
    }

    public int page() {
        return data.get(PAGE);
    }

    public int pageCount() {
        return ChestPages.pageCount(data.get(SIZE));
    }

    public int moduleSlots() {
        return data.get(MODULE_SLOTS);
    }

    public int pageSlots() {
        return rows * ChestPages.COLUMNS;
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (!(page instanceof PageContainer pages)) {
            return false;
        }
        int target = pages.page + (id == NEXT_PAGE_BUTTON ? 1 : -1);
        pages.page = ChestPages.clampPage(target, pages.chest.getContainerSize());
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
        int playerStart = pageSlots() + Material.Chest.MAX_MODULE_SLOTS;
        if (index < playerStart) {
            if (!moveItemStackTo(stack, playerStart, slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else {
            if (stack.is(ModTags.MODULES)) {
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
            return ChestPages.inventorySlot(page(), getContainerSlot(), data.get(SIZE)) >= 0;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return isActive();
        }
    }

    private class ModuleSlot extends Slot {
        ModuleSlot(Container container, int slot, int x, int y) {
            super(container, slot, x, y);
        }

        @Override
        public boolean isActive() {
            return getContainerSlot() < moduleSlots();
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return isActive() && stack.is(ModTags.MODULES);
        }

        @Override
        public int getMaxStackSize() {
            return 1;
        }
    }

    /** Server view of the current page of the chest: visible slot {@code i} is inventory slot {@code page * 54 + i}. */
    private static final class PageContainer implements Container {
        private final ChestBlockEntity chest;
        private int page;

        PageContainer(ChestBlockEntity chest) {
            this.chest = chest;
        }

        private int slot(int visibleSlot) {
            return ChestPages.inventorySlot(page, visibleSlot, chest.getContainerSize());
        }

        @Override
        public int getContainerSize() {
            return ChestPages.rows(chest.getContainerSize()) * ChestPages.COLUMNS;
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

        @Override
        public boolean stillValid(Player player) {
            return chest.stillValid(player);
        }

        @Override
        public void startOpen(Player player) {
            chest.startOpen(player);
        }

        @Override
        public void stopOpen(Player player) {
            chest.stopOpen(player);
        }

        @Override
        public void clearContent() {}
    }
}
