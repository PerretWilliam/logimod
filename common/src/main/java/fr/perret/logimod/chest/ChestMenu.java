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
 * Shows up to 6 rows of a chest, its module slots and the player inventory.
 *
 * <p>The server maps the visible slots to the rows the player scrolled to; the client only sees the visible slots and
 * learns the first row, the inventory size and the module slot count through {@link ContainerData}. Scrolling is a menu
 * button click whose id is the first visible row, so no custom packet is needed.
 */
public class ChestMenu extends AbstractContainerMenu {
    /** Both halves of a double chest bring their modules. */
    private static final int MAX_MODULE_SLOTS = 2 * Material.MAX_MODULE_SLOTS;

    private static final int SCROLL = 0;
    private static final int SIZE = 1;
    private static final int MODULE_SLOTS = 2;

    private final int rows;
    private final boolean scrolls;
    private final Container view;
    private final Container modules;
    private final ContainerData data;
    private final @Nullable ChestBlockEntity chest;

    private ChestMenu(
            int containerId,
            Inventory inventory,
            int rows,
            boolean scrolls,
            Container view,
            Container modules,
            ContainerData data,
            @Nullable ChestBlockEntity chest) {
        super(ModMenus.chest(rows, scrolls), containerId);
        this.rows = rows;
        this.scrolls = scrolls;
        this.view = view;
        this.modules = modules;
        this.data = data;
        this.chest = chest;
        view.startOpen(inventory.player);

        for (int row = 0; row < rows; row++) {
            for (int column = 0; column < ChestRows.COLUMNS; column++) {
                addSlot(new ViewSlot(view, column + row * ChestRows.COLUMNS, 8 + column * 18, 18 + row * 18));
            }
        }
        for (int i = 0; i < MAX_MODULE_SLOTS; i++) {
            addSlot(new ModuleSlot(modules, i, this::moduleSlots, stack -> stack.is(ModTags.CHEST_MODULES)));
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

    public static ChestMenu client(int rows, boolean scrolls, int containerId, Inventory inventory) {
        return new ChestMenu(
                containerId,
                inventory,
                rows,
                scrolls,
                new SimpleContainer(rows * ChestRows.COLUMNS),
                new SimpleContainer(MAX_MODULE_SLOTS),
                new SimpleContainerData(3),
                null);
    }

    public static ChestMenu server(int containerId, Inventory inventory, ChestBlockEntity chest) {
        var view = new ChestView(chest);
        Container modules = chest.allModules();
        ContainerData data = new ContainerData() {
            @Override
            public int get(int index) {
                return switch (index) {
                    case SCROLL -> view.scroll;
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
        int size = chest.getContainerSize();
        return new ChestMenu(
                containerId,
                inventory,
                ChestRows.visible(size),
                ChestRows.maxScroll(size) > 0,
                view,
                modules,
                data,
                chest);
    }

    public boolean isFor(ChestBlockEntity chest) {
        return view instanceof ChestView chestView && (chestView.chest == chest || chestView.partner == chest);
    }

    public int rows() {
        return rows;
    }

    /** Whether the screen has a scroll bar. */
    public boolean scrolls() {
        return scrolls;
    }

    /** First visible row. */
    public int scroll() {
        return data.get(SCROLL);
    }

    public int maxScroll() {
        return ChestRows.maxScroll(data.get(SIZE));
    }

    public int moduleSlots() {
        return data.get(MODULE_SLOTS);
    }

    public int visibleSlots() {
        return rows * ChestRows.COLUMNS;
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (!(view instanceof ChestView chestView)) {
            return false;
        }
        chestView.scroll = Math.clamp(id, 0, maxScroll());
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
        int playerStart = visibleSlots() + MAX_MODULE_SLOTS;
        if (index < playerStart) {
            if (!moveItemStackTo(stack, playerStart, slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else {
            if (stack.is(ModTags.CHEST_MODULES)) {
                moveItemStackTo(stack, visibleSlots(), playerStart, false);
            }
            if (chest != null) {
                insertIntoChest(stack);
            } else {
                // Client prediction: the server inserts into every row and syncs the result.
                moveItemStackTo(stack, 0, visibleSlots(), false);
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

    /** Shift-click from the player: fills existing stacks, then empty slots, visible or not. */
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
        return view.stillValid(player);
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        view.stopOpen(player);
    }

    private class ViewSlot extends Slot {
        ViewSlot(Container container, int slot, int x, int y) {
            super(container, slot, x, y);
        }

        @Override
        public boolean isActive() {
            return ChestRows.inventorySlot(scroll(), getContainerSlot(), data.get(SIZE)) >= 0;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return isActive();
        }
    }

    /** Server view of the visible rows of the chest: see {@link ChestRows#inventorySlot}. */
    private static final class ChestView implements Container {
        private final ChestBlockEntity chest;
        /** The other half when the menu opened. */
        private final @Nullable ChestBlockEntity partner;

        /** Replaced when the chest is linked or upgraded. */
        private final Container modules;

        private int scroll;

        ChestView(ChestBlockEntity chest) {
            this.chest = chest;
            this.partner = chest.partner();
            this.modules = chest.modules();
        }

        private int slot(int visibleSlot) {
            return ChestRows.inventorySlot(scroll, visibleSlot, chest.getContainerSize());
        }

        @Override
        public int getContainerSize() {
            return ChestRows.visible(chest.getContainerSize()) * ChestRows.COLUMNS;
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

        /** Closes when the chest gains or loses a half, is linked or upgraded: its slots are no longer the ones of this menu. */
        @Override
        public boolean stillValid(Player player) {
            return chest.partner() == partner && chest.modules() == modules && chest.stillValid(player);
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
