package fr.perret.logimod.chest;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

/** What the sorting and compacting modules do to the contents of a chest. Server side only. */
final class ChestModules {
    /** {@code count} of an item craft one {@code result}, which crafts exactly the same items back. */
    private record Compaction(int count, ItemStack result) {}

    /** Looked up once per item: a data pack reload creates a new recipe manager, so it starts over. */
    private static final Map<RecipeManager, Map<Item, Optional<Compaction>>> COMPACTIONS =
            Collections.synchronizedMap(new WeakHashMap<>());

    private ChestModules() {}

    /** Merges the stacks and orders them by item id, then by size. */
    static void sort(NonNullList<ItemStack> items) {
        List<ItemStack> sorted = new ArrayList<>();
        for (ItemStack item : items) {
            ItemStack stack = item.copy();
            for (ItemStack target : sorted) {
                if (stack.isEmpty()) {
                    break;
                }
                if (ItemStack.isSameItemSameComponents(target, stack)) {
                    int moved = Math.min(stack.getCount(), target.getMaxStackSize() - target.getCount());
                    if (moved > 0) {
                        target.grow(moved);
                        stack.shrink(moved);
                    }
                }
            }
            if (!stack.isEmpty()) {
                sorted.add(stack);
            }
        }
        sorted.sort(Comparator.comparing((ItemStack stack) -> BuiltInRegistries.ITEM.getKey(stack.getItem()))
                .thenComparing(ItemStack::getCount, Comparator.reverseOrder()));
        for (int i = 0; i < items.size(); i++) {
            items.set(i, i < sorted.size() ? sorted.get(i) : ItemStack.EMPTY);
        }
    }

    /**
     * Crafts every item that has a reversible 3x3 or 2x2 recipe, as long as the result fits.
     *
     * @return whether something was crafted
     */
    static boolean compact(Level level, NonNullList<ItemStack> items) {
        boolean changed = false;
        // A result may itself be compacted (nuggets, ingots, blocks): start again until nothing changes.
        for (int i = 0; i < items.size(); i++) {
            ItemStack stack = items.get(i);
            if (!isPlain(stack)) {
                continue;
            }
            Item item = stack.getItem();
            Optional<Compaction> compaction = compaction(level, item);
            boolean crafted = false;
            while (compaction.isPresent() && craft(items, item, compaction.get())) {
                crafted = true;
            }
            if (crafted) {
                changed = true;
                i = -1;
            }
        }
        return changed;
    }

    /** Renamed or otherwise modified items are left alone: crafting would lose their data. */
    private static boolean isPlain(ItemStack stack) {
        return !stack.isEmpty() && stack.getComponentsPatch().isEmpty();
    }

    private static boolean is(ItemStack stack, Item item) {
        return stack.is(item) && isPlain(stack);
    }

    private static boolean craft(NonNullList<ItemStack> items, Item item, Compaction compaction) {
        int available = 0;
        for (ItemStack stack : items) {
            available += is(stack, item) ? stack.getCount() : 0;
        }
        int target = available < compaction.count() ? -1 : findTarget(items, item, compaction);
        if (target < 0) {
            return false;
        }
        int remaining = compaction.count();
        if (is(items.get(target), item)) {
            remaining -= items.get(target).getCount();
            items.set(target, ItemStack.EMPTY);
        }
        for (int i = items.size() - 1; i >= 0 && remaining > 0; i--) {
            ItemStack stack = items.get(i);
            if (is(stack, item)) {
                int taken = Math.min(remaining, stack.getCount());
                remaining -= taken;
                stack.shrink(taken);
                if (stack.isEmpty()) {
                    items.set(i, ItemStack.EMPTY);
                }
            }
        }
        if (items.get(target).isEmpty()) {
            items.set(target, compaction.result().copy());
        } else {
            items.get(target).grow(1);
        }
        return true;
    }

    /** Slot for the result: a stack with room, else an empty slot, else a slot the ingredients leave empty; or -1. */
    private static int findTarget(NonNullList<ItemStack> items, Item item, Compaction compaction) {
        int empty = -1;
        int emptied = -1;
        for (int i = 0; i < items.size(); i++) {
            ItemStack stack = items.get(i);
            if (stack.isEmpty()) {
                empty = empty < 0 ? i : empty;
            } else if (ItemStack.isSameItemSameComponents(stack, compaction.result())
                    && stack.getCount() < stack.getMaxStackSize()) {
                return i;
            } else if (is(stack, item) && stack.getCount() <= compaction.count()) {
                emptied = i;
            }
        }
        return empty >= 0 ? empty : emptied;
    }

    private static Optional<Compaction> compaction(Level level, Item item) {
        return COMPACTIONS
                .computeIfAbsent(level.getRecipeManager(), manager -> new ConcurrentHashMap<>())
                .computeIfAbsent(item, key -> findCompaction(level, key, 3).or(() -> findCompaction(level, key, 2)));
    }

    private static Optional<Compaction> findCompaction(Level level, Item item, int side) {
        int count = side * side;
        ItemStack result = craft(level, side, new ItemStack(item));
        if (result.getCount() != 1 || !isPlain(result)) {
            return Optional.empty();
        }
        ItemStack back = craft(level, 1, result);
        return is(back, item) && back.getCount() == count
                ? Optional.of(new Compaction(count, result))
                : Optional.empty();
    }

    /** Result of a square filled with the ingredient; empty if there is no such recipe. */
    private static ItemStack craft(Level level, int side, ItemStack ingredient) {
        var input = CraftingInput.of(side, side, Collections.nCopies(side * side, ingredient));
        return level.getRecipeManager()
                .getRecipeFor(RecipeType.CRAFTING, input, level)
                .map(recipe -> recipe.value().assemble(input, level.registryAccess()))
                .orElse(ItemStack.EMPTY);
    }
}
