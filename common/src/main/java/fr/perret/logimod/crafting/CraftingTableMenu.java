package fr.perret.logimod.crafting;

import fr.perret.logimod.material.Material;
import fr.perret.logimod.module.ModuleSlot;
import fr.perret.logimod.registry.ModItems;
import fr.perret.logimod.registry.ModMenus;
import java.util.stream.IntStream;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Recipe modules, ingredients, results, speed modules, then the player inventory. */
public class CraftingTableMenu extends AbstractContainerMenu {
    public static final int RECIPES_Y = 18;
    public static final int INPUTS_Y = 50;
    public static final int RESULTS_Y = 118;
    public static final int INVENTORY_Y = 151;

    private static final int RECIPE_SLOTS = 0;
    private static final int MODULE_SLOTS = 1;
    private static final int COOLDOWN = 2;
    private static final int COOLDOWN_TICKS = 3;
    private static final int ORDERS = 4;
    private static final int DATA_COUNT = ORDERS + Material.MAX_RECIPES;

    static final int INPUT_START = Material.MAX_RECIPES;
    static final int MODULE_START = INPUT_START + CraftingTableBlockEntity.SIZE;
    static final int PLAYER_START = MODULE_START + Material.MAX_MODULE_SLOTS;

    private final Container table;
    private final Container recipes;
    private final ContainerData data;

    private CraftingTableMenu(
            int containerId,
            Inventory inventory,
            Container table,
            Container recipes,
            Container modules,
            ContainerData data) {
        super(ModMenus.CRAFTING_TABLE, containerId);
        this.table = table;
        this.recipes = recipes;
        this.data = data;
        for (int i = 0; i < Material.MAX_RECIPES; i++) {
            addSlot(new ModuleSlot(
                    recipes,
                    i,
                    8 + i * 18,
                    RECIPES_Y,
                    this::recipeSlots,
                    stack -> RecipePattern.of(stack).isPresent()));
        }
        for (int i = 0; i < CraftingTableBlockEntity.INPUTS; i++) {
            addSlot(new Slot(table, i, 8 + i % 9 * 18, INPUTS_Y + i / 9 * 18) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return isIngredient(stack);
                }
            });
        }
        for (int i = 0; i < CraftingTableBlockEntity.RESULTS; i++) {
            addSlot(new Slot(table, CraftingTableBlockEntity.INPUTS + i, 8 + i * 18, RESULTS_Y) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return false;
                }
            });
        }
        for (int i = 0; i < Material.MAX_MODULE_SLOTS; i++) {
            addSlot(new ModuleSlot(
                    modules,
                    i,
                    this::moduleSlots,
                    stack -> CraftingTableBlockEntity.isSpeedModule(
                            stack, inventory.player.level().registryAccess())));
        }
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(new Slot(inventory, column + row * 9 + 9, 8 + column * 18, INVENTORY_Y + row * 18));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlot(new Slot(inventory, column, 8 + column * 18, INVENTORY_Y + 58));
        }
        addDataSlots(data);
    }

    public static CraftingTableMenu client(int containerId, Inventory inventory) {
        return new CraftingTableMenu(
                containerId,
                inventory,
                new SimpleContainer(CraftingTableBlockEntity.SIZE),
                new SimpleContainer(Material.MAX_RECIPES),
                new SimpleContainer(Material.MAX_MODULE_SLOTS),
                new SimpleContainerData(DATA_COUNT));
    }

    static CraftingTableMenu server(int containerId, Inventory inventory, CraftingTableBlockEntity table) {
        ContainerData data = new ContainerData() {
            @Override
            public int get(int index) {
                return switch (index) {
                    case RECIPE_SLOTS -> table.recipeSlots();
                    case MODULE_SLOTS -> table.moduleSlots();
                    case COOLDOWN -> table.cooldown();
                    case COOLDOWN_TICKS -> table.cooldownTicks();
                    default -> table.ordered(index - ORDERS);
                };
            }

            @Override
            public void set(int index, int value) {}

            @Override
            public int getCount() {
                return DATA_COUNT;
            }
        };
        return new CraftingTableMenu(containerId, inventory, table, table.recipes(), table.modules(), data);
    }

    public int recipeSlots() {
        return data.get(RECIPE_SLOTS);
    }

    public int moduleSlots() {
        return data.get(MODULE_SLOTS);
    }

    /** Ticks between two crafts, modules included. */
    public int cooldownTicks() {
        return data.get(COOLDOWN_TICKS);
    }

    /** How much of the cooldown is over, from 0 to 1. 0 when the table is idle. */
    public float progress() {
        int left = data.get(COOLDOWN);
        return left == 0 ? 0.0F : 1.0F - (float) left / Math.max(1, cooldownTicks());
    }

    /** Crafts a terminal still waits for. */
    public int ordered(int recipe) {
        return data.get(ORDERS + recipe);
    }

    /** From the modules, which the client knows as well. */
    private boolean isIngredient(ItemStack stack) {
        return IntStream.range(0, recipeSlots())
                .anyMatch(slot -> RecipePattern.of(recipes.getItem(slot))
                        .filter(recipe -> recipe.uses(stack))
                        .isPresent());
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        boolean moved;
        if (index < PLAYER_START) {
            moved = moveItemStackTo(stack, PLAYER_START, slots.size(), true);
        } else if (stack.is(ModItems.RECIPE_MODULE)) {
            moved = moveItemStackTo(stack, 0, INPUT_START, false);
        } else {
            moved = moveItemStackTo(stack, MODULE_START, PLAYER_START, false)
                    || moveItemStackTo(stack, INPUT_START, INPUT_START + CraftingTableBlockEntity.INPUTS, false);
        }
        if (!moved) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return original;
    }

    @Override
    public boolean stillValid(Player player) {
        return table.stillValid(player);
    }
}
