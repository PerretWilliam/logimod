package fr.perret.logimod.central;

import fr.perret.logimod.crafting.CraftingTableBlockEntity;
import fr.perret.logimod.material.Material;
import fr.perret.logimod.material.MaterialBlockItem;
import fr.perret.logimod.material.MaterialHolder;
import fr.perret.logimod.registry.ModBlockEntities;
import fr.perret.logimod.registry.ModComponents;
import fr.perret.logimod.registry.ModItems;
import java.util.stream.IntStream;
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
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** Only holds a material and modules: the items stay in the inventories of the {@link CentralNetwork}. */
public class CentralBlockEntity extends BlockEntity implements MaterialHolder, MenuProvider {
    private static final String MATERIAL_TAG = "material";
    private static final String MODULES_TAG = "modules";

    private @Nullable ResourceKey<Material> material;
    /** Always the maximum size; only the first {@link #moduleSlots()} count. */
    private final SimpleContainer modules = new SimpleContainer(Material.MAX_MODULE_SLOTS);

    public CentralBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CENTRAL, pos, state);
        modules.addListener(container -> setChanged());
    }

    @Override
    public @Nullable ResourceKey<Material> materialKey() {
        return material;
    }

    public void setMaterial(ResourceKey<Material> material) {
        this.material = material;
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    public SimpleContainer modules() {
        return modules;
    }

    int moduleSlots() {
        return material()
                .flatMap(Material::central)
                .map(Material.Central::moduleSlots)
                .orElse(0);
    }

    /** How many inventories it reaches. */
    int limit() {
        return material()
                .flatMap(Material::central)
                .map(Material.Central::inventories)
                .orElse(0);
    }

    /** The network that crafts ordered from here use, or null if the module or the way to the table is missing. */
    public @Nullable CentralNetwork craftingNetwork(CraftingTableBlockEntity table) {
        boolean hasModule = IntStream.range(0, moduleSlots())
                .anyMatch(slot -> modules.getItem(slot).is(ModItems.AUTO_CRAFT_MODULE));
        if (!hasModule || !(level instanceof ServerLevel serverLevel)) {
            return null;
        }
        CentralNetwork network = CentralNetwork.find(serverLevel, worldPosition, limit());
        return network.tables().contains(table) ? network : null;
    }

    @Override
    public Component getDisplayName() {
        Block block = getBlockState().getBlock();
        return material == null ? block.getName() : MaterialBlockItem.name(block, material);
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        return CentralMenu.server(containerId, inventory, this);
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        material = input.get(ModComponents.MATERIAL);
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
        tag.put(MODULES_TAG, ContainerHelper.saveAllItems(new CompoundTag(), modules.getItems(), registries));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        var oldMaterial = material;
        ResourceLocation id = ResourceLocation.tryParse(tag.getString(MATERIAL_TAG));
        material = id == null ? null : ResourceKey.create(Material.REGISTRY, id);
        modules.getItems().clear();
        ContainerHelper.loadAllItems(tag.getCompound(MODULES_TAG), modules.getItems(), registries);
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
