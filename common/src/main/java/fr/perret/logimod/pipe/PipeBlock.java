package fr.perret.logimod.pipe;

import fr.perret.logimod.material.MaterialBlock;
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
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A pipe, straight or bent depending on its neighbors. It connects by itself to pipes of the same kind, whatever their
 * material, and to the blocks it can exchange with (inventories or tanks); a wrench changes a face.
 */
public abstract class PipeBlock extends MaterialBlock {
    private static final List<EnumProperty<PipeConnection>> CONNECTIONS = properties(PipeConnection.values());
    private static final VoxelShape[] SHAPES = shapes(5.0);

    protected PipeBlock(Properties properties) {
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

    /** Whether this is a pipe of the same kind, or another block that is part of its network. */
    protected abstract boolean connectsTo(Block other);

    /** Whether the block exposes what this pipe carries on this side. */
    protected abstract boolean hasStorage(ServerLevel level, BlockPos pos, Direction side);

    /** Whether a face may be opened towards the world, see {@link FaceMode#SPILL}. */
    protected boolean canSpill() {
        return false;
    }

    /** Translation key of what a face does, shown when a wrench changes it. */
    protected String describe(PipeConnection connection, FaceMode mode) {
        return "message.logimod.pipe." + connection.getSerializedName();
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
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        connections().forEach(builder::add);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shapes()[faces(state, PipeConnection.PIPE, PipeConnection.INPUT, PipeConnection.OUTPUT)];
    }

    // Connections depend on the block entities of the server: the client waits for the state it sends.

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
        return level.getBlockEntity(pos) instanceof PipeBlockEntity pipe ? pipe.mode(face) : FaceMode.OUTPUT;
    }

    private PipeConnection findConnection(ServerLevel level, BlockPos pos, Direction face, FaceMode mode) {
        BlockPos neighbor = pos.relative(face);
        if (mode == FaceMode.DISABLED || !level.isLoaded(neighbor)) {
            return PipeConnection.NONE;
        }
        if (connectsTo(level.getBlockState(neighbor).getBlock())) {
            return mode(level, neighbor, face.getOpposite()) == FaceMode.DISABLED
                    ? PipeConnection.NONE
                    : PipeConnection.PIPE;
        }
        if (isBridge() || !hasStorage(level, neighbor, face.getOpposite())) {
            return mode == FaceMode.SPILL ? PipeConnection.OUTPUT : PipeConnection.NONE;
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
            Direction face = clickedFace(hit);
            configure(serverLevel, pos, face)
                    .ifPresent(connection -> player.displayClientMessage(
                            Component.translatable(describe(connection, mode(serverLevel, pos, face))), true));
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
     * Cycles a face: output, input, disabled in front of a storage; connected or not in front of a pipe; open to the
     * world or not anywhere else, if the pipe can spill.
     *
     * @return the new connection, or empty if there is nothing to connect to
     */
    public Optional<PipeConnection> configure(ServerLevel level, BlockPos pos, Direction face) {
        BlockPos neighborPos = pos.relative(face);
        if (isBridge()
                || !level.isLoaded(neighborPos)
                || !(level.getBlockEntity(pos) instanceof PipeBlockEntity pipe)) {
            return Optional.empty();
        }
        BlockState state = level.getBlockState(pos);
        if (connectsTo(level.getBlockState(neighborPos).getBlock())) {
            if (state.getValue(connection(face)) == PipeConnection.PIPE) {
                pipe.setMode(face, FaceMode.DISABLED);
            } else {
                // Either side may have been disabled: one click restores the connection from both.
                pipe.setMode(face, FaceMode.OUTPUT);
                if (level.getBlockEntity(neighborPos) instanceof PipeBlockEntity neighbor) {
                    neighbor.setMode(face.getOpposite(), FaceMode.OUTPUT);
                }
            }
        } else if (hasStorage(level, neighborPos, face.getOpposite())) {
            pipe.setMode(face, pipe.mode(face).next());
        } else if (canSpill()) {
            pipe.setMode(face, pipe.mode(face) == FaceMode.SPILL ? FaceMode.OUTPUT : FaceMode.SPILL);
        } else {
            return Optional.empty();
        }
        PipeConnection connection = findConnection(level, pos, face, pipe.mode(face));
        // Notifies the neighbor, which updates its own side.
        level.setBlockAndUpdate(pos, state.setValue(connection(face), connection));
        return Optional.of(connection);
    }
}
