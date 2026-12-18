package fr.perret.logimod.pipe;

import com.mojang.serialization.MapCodec;
import fr.perret.logimod.material.MaterialBlock;
import fr.perret.logimod.platform.ItemTransfer;
import fr.perret.logimod.registry.ModBlockEntities;
import fr.perret.logimod.registry.ModTags;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * A pipe, straight or bent depending on its neighbors. It connects by itself to pipes of any material and to
 * inventories; a wrench changes a face.
 */
public class ItemPipeBlock extends MaterialBlock {
    public static final MapCodec<ItemPipeBlock> CODEC = simpleCodec(ItemPipeBlock::new);
    private static final List<EnumProperty<PipeConnection>> CONNECTIONS = properties(PipeConnection.values());
    private static final VoxelShape[] SHAPES = shapes(5.0);

    public ItemPipeBlock(Properties properties) {
        super(properties);
        BlockState state = defaultBlockState();
        for (Direction face : Direction.values()) {
            state = state.setValue(connection(face), PipeConnection.NONE);
        }
        registerDefaultState(state);
    }

    protected static List<EnumProperty<PipeConnection>> properties(PipeConnection... values) {
        return Arrays.stream(Direction.values())
                .map(face -> EnumProperty.create(face.getName(), PipeConnection.class, values))
                .toList();
    }

    /** One shape per set of connected faces, for a core starting at {@code min} pixels. */
    protected static VoxelShape[] shapes(double min) {
        double max = 16.0 - min;
        VoxelShape[] arms = {
            Block.box(5, 0, 5, 11, min, 11),
            Block.box(5, max, 5, 11, 16, 11),
            Block.box(5, 5, 0, 11, 11, min),
            Block.box(5, 5, max, 11, 11, 16),
            Block.box(0, 5, 5, min, 11, 11),
            Block.box(max, 5, 5, 16, 11, 11)
        };
        VoxelShape[] shapes = new VoxelShape[1 << PipeGraph.FACES];
        for (int faces = 0; faces < shapes.length; faces++) {
            VoxelShape shape = Block.box(min, min, min, max, max, max);
            for (int face = 0; face < arms.length; face++) {
                if ((faces & 1 << face) != 0) {
                    shape = Shapes.or(shape, arms[face]);
                }
            }
            shapes[faces] = shape;
        }
        return shapes;
    }

    /** The state property of each face, by {@link Direction} ordinal. Called by the superclass constructor. */
    protected List<EnumProperty<PipeConnection>> connections() {
        return CONNECTIONS;
    }

    protected VoxelShape[] shapes() {
        return SHAPES;
    }

    /** Whether items only go straight through, see {@link ItemPipeBridgeBlock}. */
    public boolean isBridge() {
        return false;
    }

    public final EnumProperty<PipeConnection> connection(Direction face) {
        return connections().get(face.ordinal());
    }

    /** Bit set, by {@link Direction} ordinal, of the faces whose connection is one of those given. */
    final int faces(BlockState state, PipeConnection... connections) {
        List<PipeConnection> wanted = List.of(connections);
        int faces = 0;
        for (Direction face : Direction.values()) {
            if (wanted.contains(state.getValue(connection(face)))) {
                faces |= 1 << face.ordinal();
            }
        }
        return faces;
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        connections().forEach(builder::add);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ItemPipeBlockEntity(pos, state);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shapes()[faces(state, PipeConnection.PIPE, PipeConnection.INPUT, PipeConnection.OUTPUT)];
    }

    /** Only the pipes that take items from an inventory tick. */
    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide || faces(state, PipeConnection.INPUT) == 0
                ? null
                : createTickerHelper(type, ModBlockEntities.ITEM_PIPE, ItemPipeBlockEntity::serverTick);
    }

    // Connections depend on the inventories of the server: the client waits for the state it sends.

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState state = defaultBlockState();
        if (context.getLevel() instanceof ServerLevel level) {
            for (Direction face : Direction.values()) {
                state = state.setValue(
                        connection(face), findConnection(level, context.getClickedPos(), face, FaceMode.OUTPUT));
            }
        }
        return state;
    }

    @Override
    protected BlockState updateShape(
            BlockState state,
            Direction face,
            BlockState neighborState,
            LevelAccessor accessor,
            BlockPos pos,
            BlockPos neighborPos) {
        return accessor instanceof ServerLevel level
                ? state.setValue(connection(face), findConnection(level, pos, face, mode(level, pos, face)))
                : state;
    }

    private static FaceMode mode(ServerLevel level, BlockPos pos, Direction face) {
        return level.getBlockEntity(pos) instanceof ItemPipeBlockEntity pipe ? pipe.mode(face) : FaceMode.OUTPUT;
    }

    private PipeConnection findConnection(ServerLevel level, BlockPos pos, Direction face, FaceMode mode) {
        BlockPos neighbor = pos.relative(face);
        if (mode == FaceMode.DISABLED || !level.isLoaded(neighbor)) {
            return PipeConnection.NONE;
        }
        if (level.getBlockState(neighbor).getBlock() instanceof ItemPipeBlock) {
            return mode(level, neighbor, face.getOpposite()) == FaceMode.DISABLED
                    ? PipeConnection.NONE
                    : PipeConnection.PIPE;
        }
        if (isBridge() || !ItemTransfer.INSTANCE.hasInventory(level, neighbor, face.getOpposite())) {
            return PipeConnection.NONE;
        }
        return mode == FaceMode.INPUT ? PipeConnection.INPUT : PipeConnection.OUTPUT;
    }

    @Override
    protected ItemInteractionResult useItemOn(
            ItemStack stack,
            BlockState state,
            Level level,
            BlockPos pos,
            Player player,
            InteractionHand hand,
            BlockHitResult hit) {
        if (!stack.is(ModTags.WRENCHES) || !player.mayBuild()) {
            return super.useItemOn(stack, state, level, pos, player, hand, hit);
        }
        if (level instanceof ServerLevel serverLevel) {
            configure(serverLevel, pos, clickedFace(hit))
                    .ifPresent(connection -> player.displayClientMessage(
                            Component.translatable("message.logimod.pipe." + connection.getSerializedName()), true));
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    /** The arm that was clicked or, on the core of the pipe, the side that was clicked. */
    static Direction clickedFace(BlockHitResult hit) {
        Vec3 fromCenter = hit.getLocation().subtract(Vec3.atCenterOf(hit.getBlockPos()));
        double farthest = Math.max(Math.abs(fromCenter.x), Math.max(Math.abs(fromCenter.y), Math.abs(fromCenter.z)));
        double core = 3.0 / 16.0 + 1.0E-4;
        return farthest <= core ? hit.getDirection() : Direction.getNearest(fromCenter);
    }

    /**
     * Cycles a face: output, input, disabled in front of an inventory; connected or not in front of a pipe.
     *
     * @return the new connection, or empty if there is nothing to connect to
     */
    public Optional<PipeConnection> configure(ServerLevel level, BlockPos pos, Direction face) {
        BlockPos neighborPos = pos.relative(face);
        if (isBridge()
                || !level.isLoaded(neighborPos)
                || !(level.getBlockEntity(pos) instanceof ItemPipeBlockEntity pipe)) {
            return Optional.empty();
        }
        BlockState state = level.getBlockState(pos);
        if (level.getBlockEntity(neighborPos) instanceof ItemPipeBlockEntity neighbor) {
            if (state.getValue(connection(face)) == PipeConnection.PIPE) {
                pipe.setMode(face, FaceMode.DISABLED);
            } else {
                // Either side may have been disabled: one click restores the connection from both.
                pipe.setMode(face, FaceMode.OUTPUT);
                neighbor.setMode(face.getOpposite(), FaceMode.OUTPUT);
            }
        } else if (ItemTransfer.INSTANCE.hasInventory(level, neighborPos, face.getOpposite())) {
            pipe.setMode(face, pipe.mode(face).next());
        } else {
            return Optional.empty();
        }
        PipeConnection connection = findConnection(level, pos, face, pipe.mode(face));
        // Notifies the neighbor, which updates its own side.
        level.setBlockAndUpdate(pos, state.setValue(connection(face), connection));
        return Optional.of(connection);
    }
}
