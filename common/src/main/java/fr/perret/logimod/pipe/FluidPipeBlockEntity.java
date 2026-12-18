package fr.perret.logimod.pipe;

import fr.perret.logimod.material.Material;
import fr.perret.logimod.platform.FluidTransfer;
import fr.perret.logimod.registry.ModBlockEntities;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

/**
 * The pipes with an input hold the fluid of the network: they fill from their tanks, then send to the nearest output
 * that accepts some. What no output accepts stays in the pipe.
 */
public class FluidPipeBlockEntity extends PipeBlockEntity {
    /** Amounts are in mB; cauldrons and blocks of fluid only deal in whole buckets. */
    public static final int BUCKET = 1000;

    private static final String FLUID_TAG = "fluid";
    private static final String AMOUNT_TAG = "amount";
    private static final String SHOWN_TAG = "shown";
    /** How long a network still looks full once its inputs run dry: a single bucket can be seen going through. */
    private static final int DRAIN_TICKS = 40;

    /** Only used by the server thread. */
    private static final Map<ServerLevel, PipeGraph> GRAPHS = new WeakHashMap<>();

    /** What this input carries. Kept while the pipe is empty between two transfers, until its tanks run dry. */
    private Fluid fluid = Fluids.EMPTY;

    private int amount;
    private long nextTransfer;

    /** The fluid of the network, drawn in every pipe. Synced to clients. */
    private Fluid shown = Fluids.EMPTY;

    /** What this input last showed to its network, to only update the other pipes when something changes. */
    private Fluid lastShown = Fluids.EMPTY;

    private List<Long> lastMembers = List.of();
    private long lastFlow;

    public FluidPipeBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.FLUID_PIPE, pos, state);
    }

    public static PipeGraph graph(ServerLevel level) {
        return GRAPHS.computeIfAbsent(level, key -> new PipeGraph());
    }

    @Override
    protected PipeGraph graphOf(ServerLevel level) {
        return graph(level);
    }

    @Override
    protected Optional<PipeSpeed> speed(Material material) {
        return material.fluidPipe();
    }

    /** The pipes that decide what the network does: those that bring a fluid and those that are clogged. */
    @Override
    protected boolean isMarked(PipeBlock block) {
        return isClogged() || block.faces(getBlockState(), PipeConnection.INPUT) != 0;
    }

    public Fluid fluid() {
        return fluid;
    }

    public int amount() {
        return amount;
    }

    public Fluid shown() {
        return shown;
    }

    private void setShown(ServerLevel level, Fluid fluid) {
        if (shown != fluid) {
            shown = fluid;
            setChanged();
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    /** Shows in a whole network the fluid that its inputs carry. */
    static void refresh(ServerLevel level, BlockPos pos) {
        PipeGraph graph = graph(level);
        Fluid carried = Fluids.EMPTY;
        for (long input : graph.marked(pos.asLong())) {
            if (carried == Fluids.EMPTY
                    && level.getBlockEntity(BlockPos.of(input)) instanceof FluidPipeBlockEntity pipe) {
                carried = pipe.fluid;
            }
        }
        for (long member : graph.members(pos.asLong())) {
            if (level.getBlockEntity(BlockPos.of(member)) instanceof FluidPipeBlockEntity pipe) {
                pipe.setShown(level, carried);
            }
        }
    }

    private void refreshIfNeeded(ServerLevel level) {
        if (fluid != Fluids.EMPTY) {
            lastFlow = level.getGameTime();
        } else if (level.getGameTime() - lastFlow < DRAIN_TICKS) {
            return;
        }
        List<Long> members = graph(level).members(worldPosition.asLong());
        if (fluid != lastShown || members != lastMembers) {
            lastShown = fluid;
            lastMembers = members;
            refresh(level, worldPosition);
        }
    }

    /** Called when a connection changes. */
    @Override
    public void setBlockState(BlockState state) {
        super.setBlockState(state);
        if (level instanceof ServerLevel serverLevel) {
            serverLevel.scheduleTick(worldPosition, state.getBlock(), 1);
        }
    }

    private boolean isClogged() {
        return getBlockState().getValue(FluidPipeBlock.CLOGGED);
    }

    static void serverTick(Level level, BlockPos pos, BlockState state, FluidPipeBlockEntity pipe) {
        if (level.getGameTime() >= pipe.nextTransfer) {
            pipe.nextTransfer =
                    level.getGameTime() + pipe.transfer((ServerLevel) level, (FluidPipeBlock) state.getBlock());
            pipe.refreshIfNeeded((ServerLevel) level);
        }
    }

    /** @return the delay before the next transfer */
    private int transfer(ServerLevel level, FluidPipeBlock block) {
        int inputs = block.faces(getBlockState(), PipeConnection.INPUT);
        Fluid carried = amount > 0 ? fluid : Fluids.EMPTY;
        int usableInputs = 0;
        for (Direction face : Direction.values()) {
            BlockPos source = worldPosition.relative(face);
            if ((inputs & 1 << face.ordinal()) == 0 || !level.isLoaded(source)) {
                continue;
            }
            Fluid offered = FluidTransfer.INSTANCE.peek(level, source, face.getOpposite());
            if (carried == Fluids.EMPTY) {
                carried = offered;
            } else if (react(carried, offered)) {
                clog(level);
                return IDLE_TICKS;
            }
            if (offered != Fluids.EMPTY && offered == carried) {
                usableInputs |= 1 << face.ordinal();
            }
        }
        // Only claims the network once the other inputs agree.
        fluid = amount > 0 ? fluid : Fluids.EMPTY;
        if (carried == Fluids.EMPTY || !isAccepted(level, carried)) {
            return IDLE_TICKS;
        }
        fluid = carried;
        fill(level, usableInputs);
        return amount == 0 ? IDLE_TICKS : send(level, inputs);
    }

    /** A network carries a single fluid: water and lava clog it, any other second fluid waits outside. */
    private boolean isAccepted(ServerLevel level, Fluid carried) {
        for (long pos : graph(level).marked(worldPosition.asLong())) {
            if (level.getBlockEntity(BlockPos.of(pos)) instanceof FluidPipeBlockEntity other && other != this) {
                if (other.isClogged()) {
                    return false;
                }
                if (other.fluid != Fluids.EMPTY && other.fluid != carried) {
                    if (react(other.fluid, carried)) {
                        clog(level);
                    }
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean react(Fluid first, Fluid second) {
        var a = first.defaultFluidState();
        var b = second.defaultFluidState();
        return a.is(FluidTags.WATER) && b.is(FluidTags.LAVA) || a.is(FluidTags.LAVA) && b.is(FluidTags.WATER);
    }

    /** Obsidian forms in this pipe. Its fluid is lost, like the obsidian when the pipe is broken. */
    private void clog(ServerLevel level) {
        fluid = Fluids.EMPTY;
        amount = 0;
        setChanged();
        level.setBlockAndUpdate(worldPosition, getBlockState().setValue(FluidPipeBlock.CLOGGED, true));
        level.playSound(null, worldPosition, SoundEvents.LAVA_EXTINGUISH, SoundSource.BLOCKS, 0.5F, 2.0F);
        var center = worldPosition.getCenter();
        level.sendParticles(ParticleTypes.LARGE_SMOKE, center.x, center.y, center.z, 8, 0.25, 0.25, 0.25, 0.0);
    }

    /** Below one transfer, there is always room for a bucket: a cauldron gives nothing less. */
    private void fill(ServerLevel level, int faces) {
        int perTransfer = speed().amountPerOp();
        for (Direction face : Direction.values()) {
            if ((faces & 1 << face.ordinal()) != 0 && amount < perTransfer) {
                int taken = FluidTransfer.INSTANCE.extract(
                        level,
                        worldPosition.relative(face),
                        face.getOpposite(),
                        fluid,
                        Math.min(perTransfer, perTransfer + BUCKET - amount));
                if (taken > 0) {
                    amount += taken;
                    setChanged();
                }
            }
        }
    }

    private int send(ServerLevel level, int inputs) {
        for (PipeGraph.Route route : graph(level).routes(worldPosition.asLong())) {
            Direction face = Direction.from3DDataValue(route.face());
            BlockPos pipePos = BlockPos.of(route.pipe());
            BlockPos target = pipePos.relative(face);
            if (!level.isLoaded(target) || isOwnSource(target, inputs)) {
                continue;
            }
            int offered = Math.min(amount, route.speed().amountPerOp());
            int moved = FluidTransfer.INSTANCE.insert(level, target, face.getOpposite(), fluid, offered);
            if (moved == 0
                    && offered >= BUCKET
                    && level.getBlockEntity(pipePos) instanceof FluidPipeBlockEntity pipe
                    && pipe.mode(face) == FaceMode.SPILL
                    && !FluidTransfer.INSTANCE.hasTank(level, target, face.getOpposite())
                    && spill(level, target)) {
                moved = BUCKET;
            }
            if (moved > 0) {
                amount -= moved;
                setChanged();
                return route.interval();
            }
        }
        return IDLE_TICKS;
    }

    private boolean isOwnSource(BlockPos target, int inputs) {
        for (Direction face : Direction.values()) {
            if ((inputs & 1 << face.ordinal()) != 0
                    && worldPosition.relative(face).equals(target)) {
                return true;
            }
        }
        return false;
    }

    /** Places a source block, as a bucket would. A pipe never takes it back: it only takes from tanks. */
    private boolean spill(ServerLevel level, BlockPos target) {
        BlockState block = fluid.defaultFluidState().createLegacyBlock();
        BlockState current = level.getBlockState(target);
        boolean evaporates =
                level.dimensionType().ultraWarm() && fluid.defaultFluidState().is(FluidTags.WATER);
        if (block.isAir()
                || evaporates
                || !level.isInWorldBounds(target)
                || current.getFluidState().isSource()
                || !current.canBeReplaced(fluid)) {
            return false;
        }
        if (!current.isAir() && !current.liquid()) {
            level.destroyBlock(target, true);
        }
        return level.setBlockAndUpdate(target, block);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (amount > 0) {
            putFluid(tag, FLUID_TAG, fluid);
            tag.putInt(AMOUNT_TAG, amount);
        }
        putFluid(tag, SHOWN_TAG, shown);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        fluid = getFluid(tag, FLUID_TAG);
        amount = fluid == Fluids.EMPTY ? 0 : tag.getInt(AMOUNT_TAG);
        shown = getFluid(tag, SHOWN_TAG);
    }

    private static void putFluid(CompoundTag tag, String key, Fluid fluid) {
        if (fluid != Fluids.EMPTY) {
            tag.putString(key, BuiltInRegistries.FLUID.getKey(fluid).toString());
        }
    }

    private static Fluid getFluid(CompoundTag tag, String key) {
        ResourceLocation id = ResourceLocation.tryParse(tag.getString(key));
        return id == null ? Fluids.EMPTY : BuiltInRegistries.FLUID.get(id);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        putFluid(tag, SHOWN_TAG, shown);
        return tag;
    }
}
