package fr.perret.logimod.pipe;

import fr.perret.logimod.material.Material;
import fr.perret.logimod.material.MaterialHolder;
import fr.perret.logimod.platform.ItemTransfer;
import fr.perret.logimod.registry.ModBlockEntities;
import fr.perret.logimod.registry.ModComponents;
import java.util.Arrays;
import java.util.Map;
import java.util.WeakHashMap;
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
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import org.jetbrains.annotations.Nullable;

/** A pipe or a bridge: keeps its entry of the level's {@link PipeGraph} up to date and moves items from its inputs. */
public class ItemPipeBlockEntity extends BlockEntity implements MaterialHolder {
    private static final String MATERIAL_TAG = "material";
    private static final String MODES_TAG = "modes";
    /** Delay before trying again when nothing could be moved. */
    private static final int IDLE_TICKS = 20;

    /** Only used by the server thread. Loaded pipes only, so a route never goes through an unloaded chunk. */
    private static final Map<ServerLevel, PipeGraph> GRAPHS = new WeakHashMap<>();

    private @Nullable ResourceKey<Material> material;
    private final FaceMode[] modes = new FaceMode[PipeGraph.FACES];
    private final long[] nextTransfer = new long[PipeGraph.FACES];
    private @Nullable PipeGraph.Pipe node;

    public ItemPipeBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.ITEM_PIPE, pos, state);
        Arrays.fill(modes, FaceMode.OUTPUT);
    }

    public static PipeGraph graph(ServerLevel level) {
        return GRAPHS.computeIfAbsent(level, key -> new PipeGraph());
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

    /** Changes the mode only: {@link ItemPipeBlock#configure} then updates the block state. */
    void setMode(Direction face, FaceMode mode) {
        modes[face.ordinal()] = mode;
        setChanged();
    }

    private void updateGraph() {
        if (level instanceof ServerLevel serverLevel
                && !isRemoved()
                && getBlockState().getBlock() instanceof ItemPipeBlock block) {
            node = new PipeGraph.Pipe(
                    block.faces(getBlockState(), PipeConnection.PIPE),
                    block.faces(getBlockState(), PipeConnection.OUTPUT),
                    block.isBridge(),
                    material().flatMap(Material::pipe).orElse(PipeSpeed.DEFAULT));
            graph(serverLevel).put(worldPosition.asLong(), node);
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
            graph(serverLevel).remove(worldPosition.asLong(), node);
            node = null;
        }
    }

    static void serverTick(Level level, BlockPos pos, BlockState state, ItemPipeBlockEntity pipe) {
        ItemPipeBlock block = (ItemPipeBlock) state.getBlock();
        for (Direction face : Direction.values()) {
            if (state.getValue(block.connection(face)) == PipeConnection.INPUT
                    && level.getGameTime() >= pipe.nextTransfer[face.ordinal()]) {
                pipe.nextTransfer[face.ordinal()] = level.getGameTime() + pipe.transferFrom((ServerLevel) level, face);
            }
        }
    }

    /**
     * Sends items from the inventory on a face to the nearest inventory that accepts some.
     *
     * @return the delay before the next transfer
     */
    // ponytail: a blocked input scans source slots x outputs every second; remember full outputs if profiling shows it.
    private int transferFrom(ServerLevel level, Direction face) {
        BlockPos source = worldPosition.relative(face);
        if (!level.isLoaded(source)) {
            return IDLE_TICKS;
        }
        for (PipeGraph.Route route : graph(level).routes(worldPosition.asLong())) {
            Direction targetFace = Direction.from3DDataValue(route.face());
            BlockPos target = BlockPos.of(route.pipe()).relative(targetFace);
            if (!level.isLoaded(target) || isSameInventory(level, source, target)) {
                continue;
            }
            int moved = ItemTransfer.INSTANCE.move(
                    level,
                    source,
                    face.getOpposite(),
                    target,
                    targetFace.getOpposite(),
                    route.speed().itemsPerOp());
            if (moved > 0) {
                return route.interval();
            }
        }
        return IDLE_TICKS;
    }

    /** A pipe running along a chest also has outputs into it: items must not go back where they come from. */
    private static boolean isSameInventory(ServerLevel level, BlockPos source, BlockPos target) {
        if (source.equals(target)) {
            return true;
        }
        BlockState state = level.getBlockState(source);
        return state.getBlock() instanceof ChestBlock
                && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE
                && source.relative(ChestBlock.getConnectedDirection(state)).equals(target);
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
        ResourceLocation id = ResourceLocation.tryParse(tag.getString(MATERIAL_TAG));
        material = id == null ? null : ResourceKey.create(Material.REGISTRY, id);
        byte[] ids = tag.getByteArray(MODES_TAG);
        for (int i = 0; i < modes.length; i++) {
            modes[i] = i < ids.length ? FaceMode.byId(ids[i]) : FaceMode.OUTPUT;
        }
        updateGraph();
        if (level != null && level.isClientSide) {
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
