package fr.perret.logimod.crafting;

import fr.perret.logimod.central.CentralBlockEntity;
import fr.perret.logimod.central.CentralNetwork;
import fr.perret.logimod.furnace.FurnaceModuleItem;
import fr.perret.logimod.furnace.FurnaceModuleType;
import fr.perret.logimod.furnace.FurnaceStats;
import fr.perret.logimod.material.Material;
import fr.perret.logimod.material.MaterialBlockItem;
import fr.perret.logimod.material.MaterialHolder;
import fr.perret.logimod.registry.ModBlockEntities;
import fr.perret.logimod.registry.ModComponents;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * Ingredients, results and recipe modules. Pipes and hoppers only put the ingredients of its recipes, and only take
 * results.
 *
 * <p>The recipes take turns, one craft per cooldown. A terminal may also order crafts, which come first: those take
 * their ingredients from the network of the terminal and put the result back there.
 */
public class CraftingTableBlockEntity extends BaseContainerBlockEntity implements WorldlyContainer, MaterialHolder {
    public static final int INPUTS = 27;
    public static final int RESULTS = 9;
    static final int SIZE = INPUTS + RESULTS;
    public static final int MAX_ORDER = 9999;

    /** Slots an ingredient fills when there is room for all of them: enough for the fastest table. */
    private static final int SLOTS_PER_INGREDIENT = 2;
    /** Delay before trying again when an ordered craft lacks something. */
    private static final int ORDER_RETRY_TICKS = 20;

    private static final int[] SLOTS = IntStream.range(0, SIZE).toArray();
    private static final String MATERIAL_TAG = "material";
    private static final String MODULES_TAG = "modules";
    private static final String RECIPES_TAG = "recipes";
    private static final String ORDERS_TAG = "orders";
    private static final String TERMINAL_TAG = "terminal";

    private @Nullable ResourceKey<Material> material;
    private NonNullList<ItemStack> items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
    /** Always the maximum size, like the modules; only the first {@link #recipeSlots()} count. */
    private final SimpleContainer recipes = new SimpleContainer(Material.MAX_RECIPES);

    private final SimpleContainer modules = new SimpleContainer(Material.MAX_MODULE_SLOTS);

    /** The recipe of each slot, null without one. Built again after a change. */
    private RecipePattern @Nullable [] patterns;

    private final List<RecipeManager.CachedCheck<CraftingInput, CraftingRecipe>> checks = Stream.generate(
                    () -> RecipeManager.createCheck(RecipeType.CRAFTING))
            .limit(Material.MAX_RECIPES)
            .toList();

    /** Slot of the recipe to try first. */
    private int next;

    private int cooldown;
    /** Whether something changed since no recipe could be crafted. */
    private boolean changed = true;

    /** Crafts left to do for the terminal, per slot. */
    private final int[] orders = new int[Material.MAX_RECIPES];

    private @Nullable BlockPos terminal;
    private long nextOrder;

    public CraftingTableBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CRAFTING_TABLE, pos, state);
        recipes.addListener(container -> recipesChanged());
        modules.addListener(container -> setChanged());
    }

    @Override
    public void setChanged() {
        changed = true;
        super.setChanged();
    }

    @Override
    public @Nullable ResourceKey<Material> materialKey() {
        return material;
    }

    public void setMaterial(ResourceKey<Material> material) {
        this.material = material;
        recipesChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    public SimpleContainer recipes() {
        return recipes;
    }

    public SimpleContainer modules() {
        return modules;
    }

    int recipeSlots() {
        return material()
                .flatMap(Material::craftingTable)
                .map(Material.CraftingTable::recipes)
                .orElse(0);
    }

    int moduleSlots() {
        return material()
                .flatMap(Material::craftingTable)
                .map(Material.CraftingTable::moduleSlots)
                .orElse(0);
    }

    static boolean isSpeedModule(ItemStack stack, HolderLookup.@Nullable Provider registries) {
        return stack.getItem() instanceof FurnaceModuleItem module
                && module.type() == FurnaceModuleType.SPEED
                && FurnaceModuleItem.effect(stack, registries).isPresent();
    }

    /** Ticks between two crafts: the ones of the material, divided by the speed of the modules. */
    int cooldownTicks() {
        int ticks = material()
                .flatMap(Material::craftingTable)
                .map(Material.CraftingTable::cooldownTicks)
                .orElse(1);
        float speed = 1.0F;
        for (int i = 0; i < moduleSlots(); i++) {
            if (isSpeedModule(modules.getItem(i), level.registryAccess())) {
                speed *= FurnaceModuleItem.effect(modules.getItem(i), level.registryAccess())
                        .map(FurnaceStats::speed)
                        .orElse(1.0F);
            }
        }
        return Math.max(1, Math.round(ticks / speed));
    }

    int cooldown() {
        return cooldown;
    }

    // Recipes

    /** A changed recipe cancels its order: it was for the previous one. */
    private void recipesChanged() {
        RecipePattern[] old = patterns;
        patterns = null;
        if (old != null && level != null) {
            RecipePattern[] current = patterns();
            for (int i = 0; i < orders.length; i++) {
                if (current[i] == null || old[i] == null || !current[i].sameGrid(old[i])) {
                    orders[i] = 0;
                }
            }
        }
        setChanged();
    }

    private RecipePattern[] patterns() {
        if (level == null) {
            // Too early to know the material.
            return new RecipePattern[Material.MAX_RECIPES];
        }
        if (patterns == null) {
            patterns = new RecipePattern[Material.MAX_RECIPES];
            for (int i = 0; i < recipeSlots(); i++) {
                patterns[i] = RecipePattern.of(recipes.getItem(i)).orElse(null);
            }
        }
        return patterns;
    }

    /** The recipe of a slot, null without one. */
    public @Nullable RecipePattern pattern(int slot) {
        return patterns()[slot];
    }

    boolean isIngredient(ItemStack stack) {
        return Arrays.stream(patterns()).anyMatch(pattern -> pattern != null && pattern.uses(stack));
    }

    /**
     * How many slots pipes may fill with an ingredient: an equal share, so that a common one never leaves the others
     * without room.
     */
    // ponytail: over 27 different ingredients in one table, they may still block each other; use a second table.
    private int slotsFor(ItemStack ingredient) {
        List<ItemStack> all = new ArrayList<>();
        int needed = 1;
        for (RecipePattern pattern : patterns()) {
            if (pattern == null) {
                continue;
            }
            for (ItemStack stack : pattern.ingredients()) {
                if (all.stream().noneMatch(other -> ItemStack.isSameItemSameComponents(other, stack))) {
                    all.add(stack);
                }
                if (ItemStack.isSameItemSameComponents(stack, ingredient)) {
                    needed = Math.max(needed, Math.ceilDiv(stack.getCount(), stack.getMaxStackSize()));
                }
            }
        }
        return Math.max(needed, Math.min(SLOTS_PER_INGREDIENT, INPUTS / Math.max(1, all.size())));
    }

    // Crafting

    static void serverTick(Level level, BlockPos pos, BlockState state, CraftingTableBlockEntity table) {
        table.tick((ServerLevel) level);
    }

    private void tick(ServerLevel level) {
        if (cooldown > 0) {
            cooldown--;
            return;
        }
        if (terminal != null && level.getGameTime() >= nextOrder) {
            if (craftOrder(level)) {
                cooldown = cooldownTicks() - 1;
                return;
            }
            nextOrder = level.getGameTime() + ORDER_RETRY_TICKS;
        }
        if (changed) {
            if (craftNext(level)) {
                cooldown = cooldownTicks() - 1;
            } else {
                changed = false;
            }
        }
    }

    private boolean craftNext(ServerLevel level) {
        for (int i = 0; i < Material.MAX_RECIPES; i++) {
            int slot = (next + i) % Material.MAX_RECIPES;
            if (craft(level, slot)) {
                next = (slot + 1) % Material.MAX_RECIPES;
                return true;
            }
        }
        return false;
    }

    /** Result first, then what the ingredients leave; empty if the grid crafts nothing. */
    private List<ItemStack> outputs(ServerLevel level, int slot) {
        CraftingInput input = patterns()[slot].input();
        return checks.get(slot)
                .getRecipeFor(input, level)
                .map(recipe -> {
                    List<ItemStack> outputs = new ArrayList<>();
                    outputs.add(recipe.value().assemble(input, level.registryAccess()));
                    outputs.addAll(recipe.value().getRemainingItems(input));
                    return outputs;
                })
                .filter(outputs -> !outputs.getFirst().isEmpty())
                .orElse(List.of());
    }

    /** Crafts from the ingredients of the table. Nothing changes unless everything fits. */
    private boolean craft(ServerLevel level, int slot) {
        RecipePattern pattern = patterns()[slot];
        if (pattern == null) {
            return false;
        }
        NonNullList<ItemStack> after = copy();
        for (ItemStack ingredient : pattern.ingredients()) {
            if (!take(after, ingredient)) {
                return false;
            }
        }
        List<ItemStack> outputs = outputs(level, slot);
        if (outputs.isEmpty()) {
            return false;
        }
        for (ItemStack output : outputs) {
            // An ingredient of a recipe further on stays in the table. Only further on: recipes that undo each other
            // would never let anything out.
            if (isUsedAfter(slot, output)) {
                putIngredient(after, output);
            }
            if (!put(after, INPUTS, SIZE, output)) {
                return false;
            }
        }
        items = after;
        setChanged();
        return true;
    }

    private boolean isUsedAfter(int slot, ItemStack stack) {
        for (int i = slot + 1; i < Material.MAX_RECIPES; i++) {
            if (patterns()[i] != null && patterns()[i].uses(stack)) {
                return true;
            }
        }
        return false;
    }

    private NonNullList<ItemStack> copy() {
        NonNullList<ItemStack> copy = NonNullList.withSize(SIZE, ItemStack.EMPTY);
        for (int i = 0; i < SIZE; i++) {
            copy.set(i, items.get(i).copy());
        }
        return copy;
    }

    private static boolean take(NonNullList<ItemStack> from, ItemStack ingredient) {
        int left = ingredient.getCount();
        for (int i = 0; i < INPUTS && left > 0; i++) {
            ItemStack stack = from.get(i);
            if (ItemStack.isSameItemSameComponents(stack, ingredient)) {
                int taken = Math.min(left, stack.getCount());
                stack.shrink(taken);
                left -= taken;
                if (stack.isEmpty()) {
                    from.set(i, ItemStack.EMPTY);
                }
            }
        }
        return left == 0;
    }

    /** Within the share of the ingredient; the stack keeps what does not fit. */
    private void putIngredient(NonNullList<ItemStack> into, ItemStack stack) {
        int free = slotsFor(stack) - slotsWith(into, stack);
        for (int i = 0; i < INPUTS && !stack.isEmpty(); i++) {
            boolean empty = into.get(i).isEmpty();
            if (!empty || free > 0) {
                int count = stack.getCount();
                put(into, i, i + 1, stack);
                if (empty && stack.getCount() < count) {
                    free--;
                }
            }
        }
    }

    private static int slotsWith(List<ItemStack> items, ItemStack stack) {
        return (int) items.subList(0, INPUTS).stream()
                .filter(other -> ItemStack.isSameItemSameComponents(other, stack))
                .count();
    }

    /**
     * Joins the stacks of the same item, then fills the empty slots. The given stack keeps what does not fit.
     *
     * @return whether everything fits
     */
    private static boolean put(NonNullList<ItemStack> into, int from, int to, ItemStack stack) {
        for (int pass = 0; pass < 2; pass++) {
            for (int i = from; i < to && !stack.isEmpty(); i++) {
                ItemStack target = into.get(i);
                if (pass == 0 && ItemStack.isSameItemSameComponents(target, stack)) {
                    int moved = Math.min(stack.getCount(), target.getMaxStackSize() - target.getCount());
                    if (moved > 0) {
                        target.grow(moved);
                        stack.shrink(moved);
                    }
                } else if (pass == 1 && target.isEmpty()) {
                    into.set(i, stack.split(stack.getMaxStackSize()));
                }
            }
        }
        return stack.isEmpty();
    }

    // Orders

    /** Crafts still to do for a terminal. */
    public int ordered(int slot) {
        return orders[slot];
    }

    /** Adds crafts to do with the items of the network of a terminal. The last terminal to order serves them all. */
    public void order(BlockPos terminal, int slot, int crafts) {
        if (patterns()[slot] != null && crafts > 0) {
            this.terminal = terminal;
            orders[slot] = Math.min(MAX_ORDER, orders[slot] + crafts);
            nextOrder = 0;
            setChanged();
        }
    }

    public void cancelOrder(int slot) {
        orders[slot] = 0;
        setChanged();
    }

    /** One craft of the first order that can go on; the others wait for their ingredients. */
    // ponytail: counts the whole network for each craft, about 2 ms with 64 full netherite chests; order several crafts
    // at once if profiling shows it.
    private boolean craftOrder(ServerLevel level) {
        if (Arrays.stream(orders).allMatch(order -> order == 0)) {
            terminal = null;
            return false;
        }
        if (!level.isLoaded(terminal)) {
            return false;
        }
        if (!(level.getBlockEntity(terminal) instanceof CentralBlockEntity central)) {
            Arrays.fill(orders, 0);
            terminal = null;
            setChanged();
            return false;
        }
        CentralNetwork network = central.craftingNetwork(this);
        if (network == null) {
            return false;
        }
        var available = network.count(null);
        for (int slot = 0; slot < orders.length; slot++) {
            RecipePattern pattern = patterns()[slot];
            if (orders[slot] > 0
                    && pattern != null
                    && pattern.ingredients().stream().allMatch(stack -> available.getLong(stack) >= stack.getCount())
                    && craft(level, network, slot)) {
                orders[slot]--;
                setChanged();
                return true;
            }
        }
        return false;
    }

    private boolean craft(ServerLevel level, CentralNetwork network, int slot) {
        List<ItemStack> outputs = outputs(level, slot);
        // The results must fit in the table, should the network be full.
        NonNullList<ItemStack> after = copy();
        if (outputs.isEmpty() || !outputs.stream().allMatch(stack -> put(after, INPUTS, SIZE, stack.copy()))) {
            return false;
        }
        List<ItemStack> taken = new ArrayList<>();
        boolean complete = true;
        for (ItemStack ingredient : patterns()[slot].ingredients()) {
            int count = network.extract(null, ingredient, ingredient.getCount());
            if (count > 0) {
                taken.add(ingredient.copyWithCount(count));
            }
            if (count < ingredient.getCount()) {
                // An inventory shows an item that it does not give.
                complete = false;
                break;
            }
        }
        for (ItemStack stack : complete ? outputs : taken) {
            stack.shrink(network.insert(null, stack));
            if (!put(items, INPUTS, SIZE, stack)) {
                Block.popResource(level, worldPosition.above(), stack);
            }
        }
        return complete;
    }

    // Container

    @Override
    public int getContainerSize() {
        return SIZE;
    }

    @Override
    protected NonNullList<ItemStack> getItems() {
        return items;
    }

    @Override
    protected void setItems(NonNullList<ItemStack> items) {
        this.items = items;
    }

    @Override
    public int[] getSlotsForFace(Direction side) {
        return SLOTS;
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return slot < INPUTS && isIngredient(stack);
    }

    @Override
    public boolean canPlaceItemThroughFace(int slot, ItemStack stack, @Nullable Direction direction) {
        return canPlaceItem(slot, stack)
                && (ItemStack.isSameItemSameComponents(items.get(slot), stack)
                        || slotsWith(items, stack) < slotsFor(stack));
    }

    /** What is left from a recipe that was removed leaves too. */
    @Override
    public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction direction) {
        return slot >= INPUTS || !isIngredient(stack);
    }

    @Override
    protected Component getDefaultName() {
        Block block = getBlockState().getBlock();
        return material == null ? block.getName() : MaterialBlockItem.name(block, material);
    }

    @Override
    protected AbstractContainerMenu createMenu(int containerId, Inventory inventory) {
        return CraftingTableMenu.server(containerId, inventory, this);
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        material = input.get(ModComponents.MATERIAL);
        patterns = null;
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        if (material != null) {
            components.set(ModComponents.MATERIAL, material);
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public void removeComponentsFromTag(CompoundTag tag) {
        super.removeComponentsFromTag(tag);
        tag.remove(MATERIAL_TAG);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (material != null) {
            tag.putString(MATERIAL_TAG, material.location().toString());
        }
        ContainerHelper.saveAllItems(tag, items, registries);
        tag.put(RECIPES_TAG, ContainerHelper.saveAllItems(new CompoundTag(), recipes.getItems(), registries));
        tag.put(MODULES_TAG, ContainerHelper.saveAllItems(new CompoundTag(), modules.getItems(), registries));
        if (terminal != null) {
            tag.put(TERMINAL_TAG, NbtUtils.writeBlockPos(terminal));
            tag.putIntArray(ORDERS_TAG, orders.clone());
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        var oldMaterial = material;
        ResourceLocation id = ResourceLocation.tryParse(tag.getString(MATERIAL_TAG));
        material = id == null ? null : ResourceKey.create(Material.REGISTRY, id);
        items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(tag, items, registries);
        recipes.getItems().clear();
        ContainerHelper.loadAllItems(tag.getCompound(RECIPES_TAG), recipes.getItems(), registries);
        modules.getItems().clear();
        ContainerHelper.loadAllItems(tag.getCompound(MODULES_TAG), modules.getItems(), registries);
        terminal = NbtUtils.readBlockPos(tag, TERMINAL_TAG).orElse(null);
        int[] saved = tag.getIntArray(ORDERS_TAG);
        for (int i = 0; i < orders.length; i++) {
            orders[i] = i < saved.length ? Math.clamp(saved[i], 0, MAX_ORDER) : 0;
        }
        patterns = null;
        changed = true;
        if (level != null && level.isClientSide && material != oldMaterial) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_IMMEDIATE);
        }
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /** The client only needs the material, for the tint. */
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        if (material != null) {
            tag.putString(MATERIAL_TAG, material.location().toString());
        }
        return tag;
    }
}
