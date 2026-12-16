package fr.perret.logimod.chest;

import fr.perret.logimod.material.Material;
import fr.perret.logimod.registry.ModBlockEntities;
import fr.perret.logimod.registry.ModComponents;
import java.util.Optional;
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
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * Inventory of a chest. Its size comes from the material when the chest is placed and is saved with it, so a data pack
 * that shrinks a material never deletes the items of chests already placed.
 */
public class ChestBlockEntity extends BaseContainerBlockEntity implements WorldlyContainer {
    private static final String MATERIAL_TAG = "material";
    private static final String SIZE_TAG = "size";
    private static final String MODULES_TAG = "modules";

    private @Nullable ResourceKey<Material> material;
    private NonNullList<ItemStack> items = NonNullList.create();
    private SimpleContainer modules = new SimpleContainer(0);
    private int[] slotsForFaces = new int[0];

    public ChestBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CHEST, pos, state);
    }

    public Optional<Material> material() {
        if (material == null || level == null) {
            return Optional.empty();
        }
        return Material.resolve(level.registryAccess(), material);
    }

    public int color() {
        return material().map(Material::color).orElse(Material.DEFAULT_COLOR);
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
        modules.addListener(container -> setChanged());
        slotsForFaces = IntStream.range(0, slots).toArray();
    }

    @Override
    protected Component getDefaultName() {
        return material == null ? getBlockState().getBlock().getName() : ChestItem.name(material);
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

    @Override
    public boolean canPlaceItemThroughFace(int slot, ItemStack stack, @Nullable Direction side) {
        return true;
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
