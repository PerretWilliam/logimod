package fr.perret.logimod.chest;

import com.mojang.serialization.MapCodec;
import fr.perret.logimod.material.Material;
import fr.perret.logimod.material.MaterialBlock;
import fr.perret.logimod.registry.ModBlockEntities;
import fr.perret.logimod.registry.ModComponents;
import fr.perret.logimod.registry.ModItems;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * A chest of any material. Two chests of the same material placed side by side form a double chest, with the same
 * placement rules as vanilla: sneak to keep them apart.
 */
public class ChestBlock extends MaterialBlock {
    public static final MapCodec<ChestBlock> CODEC = simpleCodec(ChestBlock::new);
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final EnumProperty<ChestType> TYPE = BlockStateProperties.CHEST_TYPE;
    private static final VoxelShape SHAPE = Block.box(1.0, 0.0, 1.0, 15.0, 14.0, 15.0);
    private static final Map<Direction, VoxelShape> HALF_SHAPES = Map.of(
            Direction.NORTH, Block.box(1.0, 0.0, 0.0, 15.0, 14.0, 15.0),
            Direction.SOUTH, Block.box(1.0, 0.0, 1.0, 15.0, 14.0, 16.0),
            Direction.WEST, Block.box(0.0, 0.0, 1.0, 15.0, 14.0, 15.0),
            Direction.EAST, Block.box(1.0, 0.0, 1.0, 16.0, 14.0, 15.0));

    public ChestBlock(Properties properties) {
        super(properties);
        registerDefaultState(
                defaultBlockState().setValue(FACING, Direction.NORTH).setValue(TYPE, ChestType.SINGLE));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, TYPE);
    }

    @Override
    public void appendHoverText(
            ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag tooltipFlag) {
        Material.of(stack, context.registries()).ifPresent(material -> {
            material.chest().ifPresent(chest -> {
                tooltip.add(Material.tooltip("slots", chest.slots()));
                tooltip.add(Material.tooltip("module_slots", chest.moduleSlots()));
            });
            material.blastResistance()
                    .ifPresent(value -> tooltip.add(Material.tooltip("blast_resistance", Math.round(value))));
        });
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction facing = context.getHorizontalDirection().getOpposite();
        Direction clicked = context.getClickedFace();
        ChestType type = ChestType.SINGLE;
        if (!context.isSecondaryUseActive()) {
            if (facing == joinableFacing(context, facing.getClockWise())) {
                type = ChestType.LEFT;
            } else if (facing == joinableFacing(context, facing.getCounterClockWise())) {
                type = ChestType.RIGHT;
            }
        } else if (clicked.getAxis().isHorizontal()) {
            // Sneaking on the side of a chest joins that one, whichever way the player looks.
            Direction other = joinableFacing(context, clicked.getOpposite());
            if (other != null && other.getAxis() != clicked.getAxis()) {
                facing = other;
                type = other.getClockWise() == clicked.getOpposite() ? ChestType.LEFT : ChestType.RIGHT;
            }
        }
        return defaultBlockState().setValue(FACING, facing).setValue(TYPE, type);
    }

    /** Facing of the neighbor if it is a single chest of the same material as the placed item. */
    private @Nullable Direction joinableFacing(BlockPlaceContext context, Direction side) {
        BlockPos pos = context.getClickedPos().relative(side);
        BlockState state = context.getLevel().getBlockState(pos);
        return state.is(this)
                        && state.getValue(TYPE) == ChestType.SINGLE
                        && context.getLevel().getBlockEntity(pos) instanceof ChestBlockEntity chest
                        // The other end would not have the new half.
                        && !chest.isLinked()
                        && Objects.equals(
                                chest.materialKey(), context.getItemInHand().get(ModComponents.MATERIAL))
                ? state.getValue(FACING)
                : null;
    }

    /** Side of the other half; null for a single chest. */
    static @Nullable Direction partnerSide(BlockState state) {
        return switch (state.getValue(TYPE)) {
            case SINGLE -> null;
            case LEFT -> state.getValue(FACING).getClockWise();
            case RIGHT -> state.getValue(FACING).getCounterClockWise();
        };
    }

    /** The new half chooses its partner, which follows here; a half that loses its partner becomes a single chest. */
    @Override
    protected BlockState updateShape(
            BlockState state,
            Direction side,
            BlockState neighbor,
            LevelAccessor level,
            BlockPos pos,
            BlockPos neighborPos) {
        boolean joined = neighbor.is(this)
                && neighbor.getValue(FACING) == state.getValue(FACING)
                && partnerSide(neighbor) == side.getOpposite();
        if (joined && state.getValue(TYPE) == ChestType.SINGLE) {
            return state.setValue(TYPE, neighbor.getValue(TYPE).getOpposite());
        }
        return !joined && partnerSide(state) == side ? state.setValue(TYPE, ChestType.SINGLE) : state;
    }

    /** Joining or losing a half changes how full the chest is. */
    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        if (oldState.is(this)) {
            level.updateNeighbourForOutputSignal(pos, this);
        }
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        BlockState rotated = state.rotate(mirror.getRotation(state.getValue(FACING)));
        return mirror == Mirror.NONE
                ? rotated
                : rotated.setValue(TYPE, state.getValue(TYPE).getOpposite());
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ChestBlockEntity(pos, state);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        Direction side = partnerSide(state);
        return side == null ? SHAPE : HALF_SHAPES.get(side);
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide
                ? createTickerHelper(type, ModBlockEntities.CHEST, ChestBlockEntity::lidAnimateTick)
                : null;
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (level.getBlockEntity(pos) instanceof ChestBlockEntity chest) {
            chest.recheckOpen();
            chest.compact();
        }
    }

    /** The linking tool is used on the chest instead of opening it. */
    @Override
    protected ItemInteractionResult useItemOn(
            ItemStack stack,
            BlockState state,
            Level level,
            BlockPos pos,
            Player player,
            InteractionHand hand,
            BlockHitResult hitResult) {
        return stack.is(ModItems.LINKING_TOOL)
                ? ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION
                : super.useItemOn(stack, state, level, pos, player, hand, hitResult);
    }

    /** A linked chest has the particles of the ender chest. */
    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (level.getBlockEntity(pos) instanceof ChestBlockEntity chest && chest.isLinked()) {
            Blocks.ENDER_CHEST.animateTick(Blocks.ENDER_CHEST.defaultBlockState(), level, pos, random);
        }
    }

    @Override
    protected InteractionResult useWithoutItem(
            BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof ChestBlockEntity chest) {
            player.openMenu(chest);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof ChestBlockEntity chest) {
            // Only what this half does not share: the other half and the other end of a link keep their items.
            chest.unlink();
            Containers.dropContents(level, pos, chest.getItems());
            Containers.dropContents(level, pos, chest.modules());
            level.updateNeighbourForOutputSignal(pos, this);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return AbstractContainerMenu.getRedstoneSignalFromBlockEntity(level.getBlockEntity(pos));
    }
}
