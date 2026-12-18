package fr.perret.logimod.chest;

import fr.perret.logimod.material.Material;
import fr.perret.logimod.material.MaterialBlockItem;
import fr.perret.logimod.material.MaterialHolder;
import fr.perret.logimod.registry.ModBlockEntities;
import fr.perret.logimod.registry.ModComponents;
import fr.perret.logimod.registry.ModItems;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.ChestLidController;
import net.minecraft.world.level.block.entity.ContainerOpenersCounter;
import net.minecraft.world.level.block.entity.LidBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * Inventory of a chest. Its size comes from the material when the chest is placed and is saved with it, so a data pack
 * that shrinks a material never deletes the items of chests already placed.
 */
public class ChestBlockEntity extends BaseContainerBlockEntity
        implements WorldlyContainer, LidBlockEntity, MaterialHolder {
    private static final String MATERIAL_TAG = "material";
    private static final String SIZE_TAG = "size";
    private static final String MODULES_TAG = "modules";
    private static final int OPEN_COUNT_EVENT = 1;
    /** Groups the items that arrive together, so that the contents are only searched once. */
    private static final int COMPACT_DELAY = 10;

    private @Nullable ResourceKey<Material> material;
    private NonNullList<ItemStack> items = NonNullList.create();
    private SimpleContainer modules = new SimpleContainer(0);
    private int[] slotsForFaces = new int[0];
    private final ChestLidController lid = new ChestLidController();
    private final ContainerOpenersCounter openers = new ContainerOpenersCounter() {
        @Override
        protected void onOpen(Level level, BlockPos pos, BlockState state) {
            sort();
            playSound(level, pos, SoundEvents.CHEST_OPEN);
        }

        @Override
        protected void onClose(Level level, BlockPos pos, BlockState state) {
            playSound(level, pos, SoundEvents.CHEST_CLOSE);
        }

        @Override
        protected void openerCountChanged(Level level, BlockPos pos, BlockState state, int count, int openCount) {
            level.blockEvent(pos, state.getBlock(), OPEN_COUNT_EVENT, openCount);
        }

        @Override
        protected boolean isOwnContainer(Player player) {
            return player.containerMenu instanceof ChestMenu menu && menu.isFor(ChestBlockEntity.this);
        }
    };

    public ChestBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CHEST, pos, state);
    }

    @Override
    public @Nullable ResourceKey<Material> materialKey() {
        return material;
    }

    public SimpleContainer modules() {
        return modules;
    }

    public void setMaterial(ResourceKey<Material> material) {
        this.material = material;
        sizeFromMaterial();
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    public void setLevel(Level level) {
        super.setLevel(level);
        sizeFromMaterial();
    }

    /** Sizes a new chest from its material. Does nothing once sized: the size of a placed chest never changes. */
    private void sizeFromMaterial() {
        if (!items.isEmpty()) {
            return;
        }
        material().flatMap(Material::chest).ifPresent(chest -> {
            resize(chest.slots(), chest.moduleSlots());
            setChanged();
        });
    }

    private void resize(int slots, int moduleSlots) {
        items = NonNullList.withSize(slots, ItemStack.EMPTY);
        modules = new SimpleContainer(moduleSlots);
        modules.addListener(container -> {
            sort();
            setChanged();
        });
        slotsForFaces = IntStream.range(0, slots).toArray();
    }

    private boolean hasModule(Item module) {
        return modules.hasAnyMatching(stack -> stack.is(module));
    }

    /** Only when the chest is opened or its modules change: items never move under the cursor of a player. */
    private void sort() {
        if (level != null && !level.isClientSide && hasModule(ModItems.SORTING_MODULE)) {
            ChestModules.sort(items);
            setChanged();
        }
    }

    @Override
    public void setChanged() {
        super.setChanged();
        if (level != null && !level.isClientSide && hasModule(ModItems.COMPACTING_MODULE)) {
            level.scheduleTick(worldPosition, getBlockState().getBlock(), COMPACT_DELAY);
        }
    }

    void compact() {
        if (hasModule(ModItems.COMPACTING_MODULE) && ChestModules.compact(level, items)) {
            setChanged();
        }
    }

    private static void playSound(Level level, BlockPos pos, SoundEvent sound) {
        level.playSound(null, pos, sound, SoundSource.BLOCKS, 0.5F, level.random.nextFloat() * 0.1F + 0.9F);
    }

    public static void lidAnimateTick(Level level, BlockPos pos, BlockState state, ChestBlockEntity chest) {
        chest.lid.tickLid();
    }

    @Override
    public float getOpenNess(float partialTick) {
        return lid.getOpenness(partialTick);
    }

    @Override
    public boolean triggerEvent(int id, int type) {
        if (id == OPEN_COUNT_EVENT) {
            lid.shouldBeOpen(type > 0);
            return true;
        }
        return super.triggerEvent(id, type);
    }

    @Override
    public void startOpen(Player player) {
        if (!remove && !player.isSpectator()) {
            openers.incrementOpeners(player, level, worldPosition, getBlockState());
        }
    }

    @Override
    public void stopOpen(Player player) {
        if (!remove && !player.isSpectator()) {
            openers.decrementOpeners(player, level, worldPosition, getBlockState());
        }
    }

    /** Closes the lid if a player left without closing the menu (scheduled by the openers counter). */
    public void recheckOpen() {
        if (!remove) {
            openers.recheckOpeners(level, worldPosition, getBlockState());
        }
    }

    @Override
    protected Component getDefaultName() {
        Block block = getBlockState().getBlock();
        return material == null ? block.getName() : MaterialBlockItem.name(block, material);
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
    public int getContainerSize() {
        return items.size();
    }

    @Override
    protected AbstractContainerMenu createMenu(int containerId, Inventory inventory) {
        return ChestMenu.server(containerId, inventory, this);
    }

    @Override
    public int[] getSlotsForFace(Direction side) {
        return slotsForFaces;
    }

    /** Pipes and hoppers go through here, unlike players: see {@link FilterModuleItem}. */
    @Override
    public boolean canPlaceItemThroughFace(int slot, ItemStack stack, @Nullable Direction side) {
        boolean filtered = false;
        for (ItemStack module : modules.getItems()) {
            var filter = FilterModuleItem.filter(module);
            if (filter.stream().anyMatch(stack.getItemHolder()::is)) {
                return true;
            }
            filtered |= !filter.isEmpty();
        }
        return !filtered;
    }

    @Override
    public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) {
        return true;
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        material = input.get(ModComponents.MATERIAL);
        sizeFromMaterial();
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
        tag.putInt(SIZE_TAG, items.size());
        ContainerHelper.saveAllItems(tag, items, registries);
        CompoundTag modulesTag = new CompoundTag();
        modulesTag.putInt(SIZE_TAG, modules.getContainerSize());
        ContainerHelper.saveAllItems(modulesTag, modules.getItems(), registries);
        tag.put(MODULES_TAG, modulesTag);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        ResourceLocation id = ResourceLocation.tryParse(tag.getString(MATERIAL_TAG));
        material = id == null ? null : ResourceKey.create(Material.REGISTRY, id);
        // The client only receives the update tag below, without size or items: it keeps its inventory empty.
        if (tag.contains(SIZE_TAG)) {
            CompoundTag modulesTag = tag.getCompound(MODULES_TAG);
            resize(tag.getInt(SIZE_TAG), modulesTag.getInt(SIZE_TAG));
            ContainerHelper.loadAllItems(tag, items, registries);
            ContainerHelper.loadAllItems(modulesTag, modules.getItems(), registries);
        }
        if (level != null && level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_IMMEDIATE);
        }
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /** Material and name only: the contents reach a client through the menu, when it opens the chest. */
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        if (material != null) {
            tag.putString(MATERIAL_TAG, material.location().toString());
        }
        if (getCustomName() != null) {
            tag.putString("CustomName", Component.Serializer.toJson(getCustomName(), registries));
        }
        return tag;
    }
}
