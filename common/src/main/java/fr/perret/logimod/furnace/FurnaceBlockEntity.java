package fr.perret.logimod.furnace;

import fr.perret.logimod.material.Material;
import fr.perret.logimod.material.MaterialBlockItem;
import fr.perret.logimod.material.MaterialHolder;
import fr.perret.logimod.registry.ModBlockEntities;
import fr.perret.logimod.registry.ModComponents;
import fr.perret.logimod.registry.ModTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * A furnace whose speed and consumption come from its material and modules. Vanilla provides the slots, their sides, the
 * fuel values of the loader and the experience; only the cooking tick is ours.
 *
 * <p>Times keep their vanilla units (a recipe needs 200, coal gives 1600): a faster furnace goes through them by larger
 * steps.
 */
public class FurnaceBlockEntity extends AbstractFurnaceBlockEntity implements MaterialHolder {
    private static final String MATERIAL_TAG = "material";
    private static final String MODULES_TAG = "modules";
    private static final String LAVA_TAG = "lava";

    /** A bucket of lava burns for 20000 ticks, in the fuel slot or in the tank. */
    private static final int BURN_PER_MB = 20;
    /** In mB, taken from the tank at once: 5 items in a vanilla furnace. */
    private static final int LAVA_STEP = 50;

    private static final int INPUT = 0;
    private static final int FUEL = 1;
    private static final int RESULT = 2;

    private final RecipeManager.CachedCheck<SingleRecipeInput, SmeltingRecipe> recipes =
            RecipeManager.createCheck(RecipeType.SMELTING);
    private @Nullable ResourceKey<Material> material;
    /** Always the maximum size; only the first {@link #moduleSlots()} count. */
    private final SimpleContainer modules = new SimpleContainer(Material.MAX_MODULE_SLOTS);

    private @Nullable FurnaceStats stats;
    /** In mB. Kept when the module is removed, but then unused. */
    private int lava;
    /** Fractions of a step not done yet. Not saved: worth less than a tick. */
    private float pendingProgress;

    private float pendingBurn;

    public FurnaceBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.FURNACE, pos, state, RecipeType.SMELTING);
        modules.addListener(container -> {
            stats = null;
            setChanged();
        });
    }

    @Override
    public @Nullable ResourceKey<Material> materialKey() {
        return material;
    }

    public void setMaterial(ResourceKey<Material> material) {
        this.material = material;
        stats = null;
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    public SimpleContainer modules() {
        return modules;
    }

    public int moduleSlots() {
        return material()
                .flatMap(Material::furnace)
                .map(Material.Furnace::moduleSlots)
                .orElse(0);
    }

    /** Values of the material with its modules applied. Cached until either changes. */
    public FurnaceStats stats() {
        if (level == null) {
            return FurnaceStats.VANILLA;
        }
        if (stats == null) {
            FurnaceStats result = material()
                    .flatMap(Material::furnace)
                    .map(furnace -> new FurnaceStats(furnace.speed(), furnace.fuelMultiplier(), 0.0F))
                    .orElse(FurnaceStats.VANILLA);
            int slots = moduleSlots();
            for (int i = 0; i < slots; i++) {
                result = FurnaceModuleItem.effect(modules.getItem(i), level.registryAccess())
                        .map(result::with)
                        .orElse(result);
            }
            stats = result;
        }
        return stats;
    }

    public int lava() {
        return lava;
    }

    public void setLava(int lava) {
        this.lava = lava;
        setChanged();
    }

    public int lavaCapacity() {
        return stats().lavaCapacity();
    }

    public int lavaRoom() {
        return Math.max(0, lavaCapacity() - lava);
    }

    private int usableLava() {
        return lavaCapacity() > 0 ? lava : 0;
    }

    /** Progress of the current item. */
    public int progressPercent() {
        return percent(DATA_COOKING_PROGRESS, DATA_COOKING_TOTAL_TIME);
    }

    /** What is left of the current fuel. */
    public int burnPercent() {
        return percent(DATA_LIT_TIME, DATA_LIT_DURATION);
    }

    private int percent(int value, int total) {
        return Math.clamp(dataAccess.get(value) * 100L / Math.max(1, dataAccess.get(total)), 0, 100);
    }

    /** Vanilla tick, with steps that depend on {@link #stats()}. */
    public static void cookTick(Level level, BlockPos pos, BlockState state, FurnaceBlockEntity furnace) {
        furnace.cook(level, pos, state);
    }

    private void cook(Level level, BlockPos pos, BlockState state) {
        FurnaceStats stats = stats();
        int burn = dataAccess.get(DATA_LIT_TIME);
        boolean wasLit = burn > 0;
        boolean changed = false;
        if (wasLit) {
            pendingBurn += stats.burnPerTick();
            int step = (int) pendingBurn;
            pendingBurn -= step;
            burn -= step;
        }

        ItemStack input = items.get(INPUT);
        int progress = dataAccess.get(DATA_COOKING_PROGRESS);
        if (!input.isEmpty()
                && (burn > 0 || usableLava() > 0 || !items.get(FUEL).isEmpty())) {
            var recipe =
                    recipes.getRecipeFor(new SingleRecipeInput(input), level).orElse(null);
            boolean canCook = recipe != null && hasRoomFor(result(recipe, level));
            if (burn <= 0 && canCook) {
                // ponytail: vanilla saves and syncs burn times as shorts, so a modded fuel above 32767 is cut there.
                int lavaUsed = Math.min(usableLava(), LAVA_STEP);
                int duration = lavaUsed > 0
                        ? lavaUsed * BURN_PER_MB
                        : Math.min(getBurnDuration(items.get(FUEL)), Short.MAX_VALUE);
                if (duration > 0) {
                    // Below 0, the last step used more than what was left: the new fuel pays for it.
                    burn = Math.max(1, (wasLit ? burn : 0) + duration);
                    dataAccess.set(DATA_LIT_DURATION, duration);
                    if (lavaUsed > 0) {
                        lava -= lavaUsed;
                    } else {
                        consumeFuel();
                    }
                    changed = true;
                }
            }
            if (burn > 0 && canCook) {
                int cookingTime = Math.max(1, recipe.value().getCookingTime());
                dataAccess.set(DATA_COOKING_TOTAL_TIME, cookingTime);
                pendingProgress += stats.speed();
                int step = (int) pendingProgress;
                pendingProgress -= step;
                progress += step;
                if (progress >= cookingTime) {
                    // The excess goes to the next item. At most one item per tick.
                    progress = Math.min(progress - cookingTime, cookingTime);
                    finish(recipe, level, stats.duplication());
                    changed = true;
                }
            } else {
                progress = 0;
            }
        } else if (burn > 0) {
            progress = 0;
        } else {
            progress = Math.max(0, progress - 2);
        }
        burn = Math.max(0, burn);
        dataAccess.set(DATA_LIT_TIME, burn);
        dataAccess.set(DATA_COOKING_PROGRESS, progress);

        boolean lit = burn > 0;
        if (wasLit != lit) {
            changed = true;
            state = state.setValue(FurnaceBlock.LIT, lit);
            level.setBlock(pos, state, Block.UPDATE_ALL);
        }
        if (changed) {
            setChanged(level, pos, state);
        }
    }

    private ItemStack result(RecipeHolder<SmeltingRecipe> recipe, Level level) {
        return recipe.value().assemble(new SingleRecipeInput(items.get(INPUT)), level.registryAccess());
    }

    private int room(ItemStack result) {
        ItemStack output = items.get(RESULT);
        if (!output.isEmpty() && !ItemStack.isSameItemSameComponents(output, result)) {
            return 0;
        }
        return getMaxStackSize(result) - output.getCount();
    }

    private boolean hasRoomFor(ItemStack result) {
        return !result.isEmpty() && room(result) >= result.getCount();
    }

    private void consumeFuel() {
        ItemStack fuel = items.get(FUEL);
        var remainder = fuel.getItem().getCraftingRemainingItem();
        fuel.shrink(1);
        if (fuel.isEmpty() && remainder != null) {
            items.set(FUEL, new ItemStack(remainder));
        }
    }

    private void finish(RecipeHolder<SmeltingRecipe> recipe, Level level, float duplication) {
        ItemStack input = items.get(INPUT);
        ItemStack result = result(recipe, level);
        if (isOre(input) && level.random.nextFloat() < duplication) {
            // With a single place left, the second item is lost rather than blocking the furnace.
            result.setCount(Math.min(result.getCount() * 2, room(result)));
        }
        ItemStack output = items.get(RESULT);
        if (output.isEmpty()) {
            items.set(RESULT, result);
        } else {
            output.grow(result.getCount());
        }
        if (input.is(Items.WET_SPONGE) && items.get(FUEL).is(Items.BUCKET)) {
            items.set(FUEL, new ItemStack(Items.WATER_BUCKET));
        }
        input.shrink(1);
        setRecipeUsed(recipe);
    }

    /** Anything else could be turned back into its ingredient and cooked again for free. */
    private static boolean isOre(ItemStack stack) {
        return stack.is(ModTags.ORES) || stack.is(ModTags.RAW_MATERIALS);
    }

    @Override
    protected Component getDefaultName() {
        Block block = getBlockState().getBlock();
        return material == null ? block.getName() : MaterialBlockItem.name(block, material);
    }

    @Override
    protected AbstractContainerMenu createMenu(int containerId, Inventory inventory) {
        ContainerData info = new ContainerData() {
            @Override
            public int get(int index) {
                return switch (index) {
                    case FurnaceMenu.MODULE_SLOTS -> moduleSlots();
                    case FurnaceMenu.SPEED -> Math.round(stats().speed() * 100);
                    case FurnaceMenu.FUEL -> Math.round(stats().fuelMultiplier() * 100);
                    case FurnaceMenu.DUPLICATION -> Math.round(stats().duplication() * 100);
                    case FurnaceMenu.LAVA -> lava / FurnaceMenu.LAVA_UNIT;
                    default -> lavaCapacity() / FurnaceMenu.LAVA_UNIT;
                };
            }

            @Override
            public void set(int index, int value) {}

            @Override
            public int getCount() {
                return FurnaceMenu.INFO_COUNT;
            }
        };
        return new FurnaceMenu(containerId, inventory, this, dataAccess, modules, info);
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        material = input.get(ModComponents.MATERIAL);
        stats = null;
        super.applyImplicitComponents(input);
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
        tag.putInt(LAVA_TAG, lava);
        tag.put(MODULES_TAG, ContainerHelper.saveAllItems(new CompoundTag(), modules.getItems(), registries));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        ResourceLocation id = ResourceLocation.tryParse(tag.getString(MATERIAL_TAG));
        material = id == null ? null : ResourceKey.create(Material.REGISTRY, id);
        lava = tag.getInt(LAVA_TAG);
        modules.getItems().clear();
        ContainerHelper.loadAllItems(tag.getCompound(MODULES_TAG), modules.getItems(), registries);
        stats = null;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /** Material only: the renderer needs nothing else, the contents reach a client through the menu. */
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        if (material != null) {
            tag.putString(MATERIAL_TAG, material.location().toString());
        }
        return tag;
    }
}
