package fr.perret.logimod.pipe;

import fr.perret.logimod.material.Material;
import fr.perret.logimod.material.MaterialHolder;
import fr.perret.logimod.registry.ModComponents;
import java.util.Arrays;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** Keeps the entry of a pipe in the {@link PipeGraph} of its level up to date. */
public abstract class PipeBlockEntity extends BlockEntity implements MaterialHolder {
    private static final String MATERIAL_TAG = "material";
    private static final String MODES_TAG = "modes";
    /** Delay before trying again when nothing could be moved. */
    protected static final int IDLE_TICKS = 20;

    private @Nullable ResourceKey<Material> material;
    private final FaceMode[] modes = new FaceMode[PipeGraph.FACES];
    private @Nullable PipeGraph.Pipe node;

    protected PipeBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        Arrays.fill(modes, FaceMode.OUTPUT);
    }

    /** The pipes of this kind that are loaded: a route never goes through an unloaded chunk. */
    protected abstract PipeGraph graphOf(ServerLevel level);

    /** Speed of the material for this kind of pipe. */
    protected abstract Optional<PipeSpeed> speed(Material material);

    /** See {@link PipeGraph.Pipe#marked()}. */
    protected boolean isMarked(PipeBlock block) {
        return false;
    }

    protected final PipeSpeed speed() {
        return material().flatMap(this::speed).orElse(PipeSpeed.DEFAULT);
    }

    @Override
    public @Nullable ResourceKey<Material> materialKey() {
        return material;
    }

    public void setMaterial(ResourceKey<Material> material) {
        this.material = material;
        updateGraph();
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    public FaceMode mode(Direction face) {
        return modes[face.ordinal()];
    }

    /** Changes the mode only: {@link PipeBlock#configure} then updates the block state. */
    void setMode(Direction face, FaceMode mode) {
        modes[face.ordinal()] = mode;
        setChanged();
    }

    private void updateGraph() {
        if (level instanceof ServerLevel serverLevel
                && !isRemoved()
                && getBlockState().getBlock() instanceof PipeBlock block) {
            node = new PipeGraph.Pipe(
                    block.faces(getBlockState(), PipeConnection.PIPE),
                    block.faces(getBlockState(), PipeConnection.INPUT),
                    block.faces(getBlockState(), PipeConnection.OUTPUT),
                    block.isBridge(),
                    speed(),
                    isMarked(block));
            graphOf(serverLevel).put(worldPosition.asLong(), node);
        }
    }

    /** Called when the pipe is placed or its chunk is loaded. */
    @Override
    public void clearRemoved() {
        super.clearRemoved();
        updateGraph();
    }

    @Override
    @SuppressWarnings("deprecation") // called by the chunk when the state changes, with no other hook
    public void setBlockState(BlockState state) {
        super.setBlockState(state);
        updateGraph();
    }

    /** Called when the pipe is broken or its chunk is unloaded. */
    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level instanceof ServerLevel serverLevel && node != null) {
            graphOf(serverLevel).remove(worldPosition.asLong(), node);
            node = null;
        }
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        material = input.get(ModComponents.MATERIAL);
        updateGraph();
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
        byte[] ids = new byte[modes.length];
        for (int i = 0; i < modes.length; i++) {
            ids[i] = (byte) modes[i].ordinal();
        }
        tag.putByteArray(MODES_TAG, ids);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        var oldMaterial = material;
        ResourceLocation id = ResourceLocation.tryParse(tag.getString(MATERIAL_TAG));
        material = id == null ? null : ResourceKey.create(Material.REGISTRY, id);
        byte[] ids = tag.getByteArray(MODES_TAG);
        for (int i = 0; i < modes.length; i++) {
            modes[i] = i < ids.length ? FaceMode.byId(ids[i]) : FaceMode.OUTPUT;
        }
        updateGraph();
        if (level != null && level.isClientSide && material != oldMaterial) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_IMMEDIATE);
        }
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /** The client only needs the material, for the tint; the connections are in the block state. */
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        if (material != null) {
            tag.putString(MATERIAL_TAG, material.location().toString());
        }
        return tag;
    }
}
