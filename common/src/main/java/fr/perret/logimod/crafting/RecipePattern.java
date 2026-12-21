package fr.perret.logimod.crafting;

import fr.perret.logimod.registry.ModComponents;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

/**
 * The recipe assigned to a module: the exact items of the crafting grid, and what they crafted when it was assigned.
 *
 * <p>The result is only there to be shown. A table always asks the recipes of the world what the grid crafts, so a
 * module can never give anything else.
 */
public final class RecipePattern {
    public static final int SIDE = 3;
    public static final int GRID = SIDE * SIDE;

    private final NonNullList<ItemStack> grid;
    private final ItemStack result;
    private final List<ItemStack> ingredients;

    private RecipePattern(NonNullList<ItemStack> grid, ItemStack result) {
        this.grid = grid;
        this.result = result;
        ingredients = merge(grid);
    }

    /** The recipe of a module, empty if it has none. */
    public static Optional<RecipePattern> of(ItemStack module) {
        ItemContainerContents contents = module.get(ModComponents.RECIPE);
        if (contents == null) {
            return Optional.empty();
        }
        NonNullList<ItemStack> items = NonNullList.withSize(GRID + 1, ItemStack.EMPTY);
        contents.copyInto(items);
        NonNullList<ItemStack> grid = NonNullList.withSize(GRID, ItemStack.EMPTY);
        for (int i = 0; i < GRID; i++) {
            grid.set(i, items.get(i).copyWithCount(1));
        }
        return Optional.of(new RecipePattern(grid, items.get(GRID)));
    }

    /** Sets the recipe of a module. An empty grid has no component, so that the module stacks with new ones. */
    static void assign(ItemStack module, List<ItemStack> grid, ItemStack result) {
        if (grid.stream().allMatch(ItemStack::isEmpty)) {
            module.remove(ModComponents.RECIPE);
            return;
        }
        List<ItemStack> items = new ArrayList<>(grid);
        items.add(result);
        module.set(ModComponents.RECIPE, ItemContainerContents.fromItems(items));
    }

    /** What the recipes of the world craft from a grid; empty if nothing. */
    static ItemStack craft(Level level, List<ItemStack> grid) {
        CraftingInput input = CraftingInput.of(SIDE, SIDE, grid);
        return level.getRecipeManager()
                .getRecipeFor(RecipeType.CRAFTING, input, level)
                .map(recipe -> recipe.value().assemble(input, level.registryAccess()))
                .orElse(ItemStack.EMPTY);
    }

    /** One stack per item, with how many it takes; may be over the maximum size of a stack. */
    private static List<ItemStack> merge(List<ItemStack> grid) {
        List<ItemStack> merged = new ArrayList<>();
        for (ItemStack item : grid) {
            if (item.isEmpty()) {
                continue;
            }
            merged.stream()
                    .filter(stack -> ItemStack.isSameItemSameComponents(stack, item))
                    .findFirst()
                    .ifPresentOrElse(stack -> stack.grow(1), () -> merged.add(item.copy()));
        }
        return List.copyOf(merged);
    }

    public List<ItemStack> grid() {
        return grid;
    }

    CraftingInput input() {
        return CraftingInput.of(SIDE, SIDE, grid);
    }

    /** May be empty: the grid may craft nothing. */
    public ItemStack result() {
        return result;
    }

    /** What one craft takes, one stack per item. */
    public List<ItemStack> ingredients() {
        return ingredients;
    }

    boolean uses(ItemStack item) {
        return ingredients.stream().anyMatch(stack -> ItemStack.isSameItemSameComponents(stack, item));
    }

    boolean sameGrid(RecipePattern other) {
        return ItemStack.listMatches(grid, other.grid);
    }
}
