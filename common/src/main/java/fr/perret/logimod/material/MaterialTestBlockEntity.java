package fr.perret.logimod.material;

import fr.perret.logimod.registry.ModBlockEntities;
import fr.perret.logimod.registry.ModComponents;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

public class MaterialTestBlockEntity extends BlockEntity {
    public static final int DEFAULT_COLOR = 0xFFFFFF;
    private static final String MATERIAL_TAG = "material";

    private @Nullable ResourceKey<Material> material;

    public MaterialTestBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.MATERIAL_TEST_BLOCK, pos, state);
    }

    public Optional<Material> material() {
        if (material == null || level == null) {
            return Optional.empty();
        }
        return Material.resolve(level.registryAccess(), material);
    }

    public int color() {
        return material().map(Material::color).orElse(DEFAULT_COLOR);
    }

    public void setMaterial(ResourceKey<Material> material) {
        this.material = material;
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        material = input.get(ModComponents.MATERIAL);
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        if (material != null) {
            components.set(ModComponents.MATERIAL, material);
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public void removeComponentsFromTag(CompoundTag tag) {
        tag.remove(MATERIAL_TAG);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        if (material != null) {
            tag.putString(MATERIAL_TAG, material.location().toString());
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        ResourceLocation id = ResourceLocation.tryParse(tag.getString(MATERIAL_TAG));
        material = id == null ? null : ResourceKey.create(Material.REGISTRY, id);
        // The chunk may have been meshed before this data arrived: rebuild it so the tint is applied.
        if (level != null && level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_IMMEDIATE);
        }
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveCustomOnly(registries);
    }
}
