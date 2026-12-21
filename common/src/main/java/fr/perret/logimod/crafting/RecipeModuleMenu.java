package fr.perret.logimod.crafting;

import fr.perret.logimod.registry.ModItems;
import fr.perret.logimod.registry.ModMenus;
import java.util.List;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * The grid of a recipe module. Its slots only show items: placing one there takes nothing from the player. Every change
 * is written to the module at once.
 */
public class RecipeModuleMenu extends AbstractContainerMenu {
    public static final int RESULT = RecipePattern.GRID;
    private static final int PLAYER_START = RESULT + 1;

    /** Shows an item that nobody owns. */
    private static final class GhostSlot extends Slot {
        GhostSlot(Container container, int slot, int x, int y) {
            super(container, slot, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return false;
        }

        @Override
        public boolean mayPickup(Player player) {
            return false;
        }
    }

    private final SimpleContainer pattern = new SimpleContainer(RecipePattern.GRID + 1);
    private final Player player;
    private final @Nullable InteractionHand hand;
    /** The module being edited; the menu closes if the player no longer holds it. */
    private final ItemStack module;

    private RecipeModuleMenu(int containerId, Inventory inventory, @Nullable InteractionHand hand) {
        super(ModMenus.RECIPE_MODULE, containerId);
        this.player = inventory.player;
        this.hand = hand;
        module = hand == null ? ItemStack.EMPTY : player.getItemInHand(hand);
        RecipePattern.of(module).ifPresent(recipe -> {
            for (int i = 0; i < RecipePattern.GRID; i++) {
                pattern.setItem(i, recipe.grid().get(i).copy());
            }
        });
        for (int i = 0; i < RecipePattern.GRID; i++) {
            addSlot(new GhostSlot(pattern, i, 30 + i % RecipePattern.SIDE * 18, 17 + i / RecipePattern.SIDE * 18));
        }
        addSlot(new GhostSlot(pattern, RESULT, 124, 35));
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(new Slot(inventory, column + row * 9 + 9, 8 + column * 18, 84 + row * 18));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlot(new Slot(inventory, column, 8 + column * 18, 142));
        }
        if (hand != null) {
            // The data packs may have changed since the recipe was assigned.
            update();
        }
    }

    public static RecipeModuleMenu client(int containerId, Inventory inventory) {
        return new RecipeModuleMenu(containerId, inventory, null);
    }

    static RecipeModuleMenu server(int containerId, Inventory inventory, InteractionHand hand) {
        return new RecipeModuleMenu(containerId, inventory, hand);
    }

    private void update() {
        List<ItemStack> grid = pattern.getItems().subList(0, RecipePattern.GRID);
        pattern.setItem(RESULT, RecipePattern.craft(player.level(), grid));
        RecipePattern.assign(module, grid, pattern.getItem(RESULT));
    }

    private void set(int slot, ItemStack stack) {
        pattern.setItem(slot, stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(1));
        // The client gets the result from the server.
        if (hand != null) {
            update();
        }
    }

    /** On the grid, any click copies the item of the cursor, or clears the slot without one. */
    @Override
    public void clicked(int slotId, int button, ClickType clickType, Player player) {
        if (slotId < 0 || slotId >= PLAYER_START) {
            super.clicked(slotId, button, clickType, player);
        } else if (slotId < RecipePattern.GRID
                && (clickType == ClickType.PICKUP || clickType == ClickType.QUICK_MOVE)) {
            set(slotId, clickType == ClickType.QUICK_MOVE ? ItemStack.EMPTY : getCarried());
        }
    }

    /** Copies the item into the first empty slot of the grid. */
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack stack = slots.get(index).getItem();
        if (index >= PLAYER_START && !stack.isEmpty()) {
            for (int i = 0; i < RecipePattern.GRID; i++) {
                if (pattern.getItem(i).isEmpty()) {
                    set(i, stack);
                    break;
                }
            }
        }
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return hand == null || module.is(ModItems.RECIPE_MODULE) && player.getItemInHand(hand) == module;
    }
}
