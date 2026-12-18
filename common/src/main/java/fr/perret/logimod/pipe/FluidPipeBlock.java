package fr.perret.logimod.pipe;

import com.mojang.serialization.MapCodec;
import fr.perret.logimod.platform.FluidTransfer;
import fr.perret.logimod.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import org.jetbrains.annotations.Nullable;

/**
 * Moves a fluid between tanks and cauldrons, or pours it into the world through a face opened with a wrench. Water and
 * lava meeting in a network clog the pipe where they meet, which stops the whole network until it is broken.
 */
public class FluidPipeBlock extends PipeBlock {
    public static final MapCodec<FluidPipeBlock> CODEC = simpleCodec(FluidPipeBlock::new);
    public static final BooleanProperty CLOGGED = BooleanProperty.create("clogged");

    public FluidPipeBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(CLOGGED, false));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(CLOGGED);
    }

    @Override
    protected boolean connectsTo(Block other) {
        return other instanceof FluidPipeBlock;
    }

    @Override
    protected boolean hasStorage(ServerLevel level, BlockPos pos, Direction side) {
        return FluidTransfer.INSTANCE.hasTank(level, pos, side);
    }

    @Override
    protected boolean canSpill() {
        return true;
    }

    @Override
    protected String describe(PipeConnection connection, FaceMode mode) {
        return switch (connection) {
            case NONE, PIPE -> super.describe(connection, mode);
            case INPUT -> "message.logimod.fluid_pipe.input";
            case OUTPUT -> "message.logimod.fluid_pipe." + (mode == FaceMode.SPILL ? "spill" : "output");
        };
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new FluidPipeBlockEntity(pos, state);
    }

    /** Scheduled when the connections change: a part cut from its inputs empties. */
    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        FluidPipeBlockEntity.refresh(level, pos);
    }

    /** Only the pipes that take a fluid from a tank tick. */
    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide || state.getValue(CLOGGED) || faces(state, PipeConnection.INPUT) == 0
                ? null
                : createTickerHelper(type, ModBlockEntities.FLUID_PIPE, FluidPipeBlockEntity::serverTick);
    }
}
