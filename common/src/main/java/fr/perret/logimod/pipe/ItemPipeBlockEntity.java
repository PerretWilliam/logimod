package fr.perret.logimod.pipe;

import fr.perret.logimod.chest.ChestBlockEntity;
import fr.perret.logimod.material.Material;
import fr.perret.logimod.platform.ItemTransfer;
import fr.perret.logimod.registry.ModBlockEntities;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;

/** A pipe or a bridge: moves items from its inputs. */
public class ItemPipeBlockEntity extends PipeBlockEntity {
    /** Only used by the server thread. */
    private static final Map<ServerLevel, PipeGraph> GRAPHS = new WeakHashMap<>();

    private final long[] nextTransfer = new long[PipeGraph.FACES];

    public ItemPipeBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.ITEM_PIPE, pos, state);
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
        return material.pipe();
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
                    route.speed().amountPerOp());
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
        if (level.getBlockEntity(source) instanceof ChestBlockEntity chest
                && level.getBlockEntity(target) instanceof ChestBlockEntity other
                && chest.sharesContentsWith(other)) {
            return true;
        }
        BlockState state = level.getBlockState(source);
        // Vanilla chests and ours share these properties.
        return state.hasProperty(ChestBlock.TYPE)
                && state.hasProperty(ChestBlock.FACING)
                && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE
                && source.relative(ChestBlock.getConnectedDirection(state)).equals(target);
    }
}
