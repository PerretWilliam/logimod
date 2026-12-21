package fr.perret.logimod.central;

import fr.perret.logimod.crafting.CraftingTableBlockEntity;
import fr.perret.logimod.furnace.FurnaceBlockEntity;
import fr.perret.logimod.pipe.ItemPipeBlock;
import fr.perret.logimod.pipe.ItemPipeBlockEntity;
import fr.perret.logimod.pipe.PipeConnection;
import fr.perret.logimod.pipe.PipeGraph;
import fr.perret.logimod.platform.ItemTransfer;
import it.unimi.dsi.fastutil.Hash;
import it.unimi.dsi.fastutil.objects.Object2LongMap;
import it.unimi.dsi.fastutil.objects.Object2LongOpenCustomHashMap;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.ObjLongConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * What a terminal reaches through its pipes, nearest first. Found again for each use, from the cached routes of the
 * pipes: it never holds an inventory that is gone or unloaded.
 *
 * <p>Furnaces, whatever the mod, and our crafting tables are not storage: their items are left alone.
 */
// ponytail: a modded inventory made of several blocks is listed once per connected block; only ours and vanilla's
// merge.
public final class CentralNetwork {
    static final Hash.Strategy<ItemStack> SAME_ITEM = new Hash.Strategy<>() {
        @Override
        public int hashCode(@Nullable ItemStack stack) {
            return ItemStack.hashItemAndComponents(stack);
        }

        @Override
        public boolean equals(@Nullable ItemStack a, @Nullable ItemStack b) {
            return a == b || a != null && b != null && ItemStack.isSameItemSameComponents(a, b);
        }
    };

    /**
     * @param side the side its pipe touches
     * @param output whether the pipe puts items into it, rather than takes them out
     */
    record Storage(BlockPos pos, Direction side, boolean output) {}

    private final ServerLevel level;
    private final List<Storage> storages = new ArrayList<>();
    private final List<FurnaceBlockEntity> furnaces = new ArrayList<>();
    private final List<CraftingTableBlockEntity> tables = new ArrayList<>();
    private boolean full;

    private CentralNetwork(ServerLevel level) {
        this.level = level;
    }

    /** @param limit maximum number of inventories, of furnaces and of crafting tables */
    static CentralNetwork find(ServerLevel level, BlockPos central, int limit) {
        CentralNetwork network = new CentralNetwork(level);
        Set<BlockPos> seen = new HashSet<>();
        for (Direction face : Direction.values()) {
            BlockPos pipe = central.relative(face);
            if (level.isLoaded(pipe)
                    && connection(level.getBlockState(pipe), face.getOpposite()) == PipeConnection.PIPE) {
                for (PipeGraph.Route route : ItemPipeBlockEntity.graph(level).storages(pipe.asLong())) {
                    network.add(route, limit, seen);
                }
            }
        }
        return network;
    }

    private static PipeConnection connection(BlockState state, Direction face) {
        return state.getBlock() instanceof ItemPipeBlock block
                ? state.getValue(block.connection(face))
                : PipeConnection.NONE;
    }

    private void add(PipeGraph.Route route, int limit, Set<BlockPos> seen) {
        BlockPos pipe = BlockPos.of(route.pipe());
        Direction face = Direction.from3DDataValue(route.face());
        BlockPos pos = pipe.relative(face);
        if (!seen.add(pos) || !level.isLoaded(pos)) {
            return;
        }
        if (level.getBlockEntity(pos) instanceof AbstractFurnaceBlockEntity furnace) {
            if (furnace instanceof FurnaceBlockEntity ours && furnaces.size() < limit) {
                furnaces.add(ours);
            }
            return;
        }
        if (level.getBlockEntity(pos) instanceof CraftingTableBlockEntity table) {
            if (tables.size() < limit) {
                tables.add(table);
            }
            return;
        }
        if (full
                || storages.stream()
                        .anyMatch(storage -> ItemPipeBlockEntity.isSameInventory(level, storage.pos(), pos))) {
            return;
        }
        if (storages.size() == limit) {
            full = true;
            return;
        }
        boolean output = connection(level.getBlockState(pipe), face) == PipeConnection.OUTPUT;
        storages.add(new Storage(pos, face.getOpposite(), output));
    }

    List<Storage> storages() {
        return storages;
    }

    List<FurnaceBlockEntity> furnaces() {
        return furnaces;
    }

    List<CraftingTableBlockEntity> tables() {
        return tables;
    }

    /** Whether inventories are left out because of the limit. */
    boolean isFull() {
        return full;
    }

    private List<Storage> storages(@Nullable BlockPos only) {
        return only == null
                ? storages
                : storages.stream()
                        .filter(storage -> storage.pos().equals(only))
                        .toList();
    }

    /** @param only the only inventory to read, or null for all of them */
    private void forEachStack(@Nullable BlockPos only, ObjLongConsumer<ItemStack> consumer) {
        for (Storage storage : storages(only)) {
            ItemTransfer.INSTANCE.forEachStack(level, storage.pos(), storage.side(), consumer);
        }
    }

    /** How many of each item there are. */
    public Object2LongMap<ItemStack> count(@Nullable BlockPos only) {
        Object2LongOpenCustomHashMap<ItemStack> counts = new Object2LongOpenCustomHashMap<>(SAME_ITEM);
        forEachStack(only, (stack, count) -> {
            if (counts.containsKey(stack)) {
                counts.addTo(stack, count);
            } else {
                // The stack of the inventory changes with it.
                counts.put(stack.copyWithCount(1), count);
            }
        });
        return counts;
    }

    /** @return how many items were taken */
    public int extract(@Nullable BlockPos only, ItemStack item, int count) {
        int taken = 0;
        for (Storage storage : storages(only)) {
            if (taken >= count) {
                break;
            }
            taken += ItemTransfer.INSTANCE.extract(level, storage.pos(), storage.side(), item, count - taken);
        }
        return taken;
    }

    /**
     * Fills the inventories that already have the item, then the others. The ones a pipe takes items from come last:
     * what is put there would leave at once.
     *
     * @return how many items were put away; the given stack does not change
     */
    public int insert(@Nullable BlockPos only, ItemStack stack) {
        List<Storage> targets = storages(only);
        int left = stack.getCount();
        for (int pass = 0; pass < 3; pass++) {
            for (Storage target : targets) {
                if (left > 0 && (pass == 2 || target.output() && (pass == 1 || contains(target, stack)))) {
                    left -= ItemTransfer.INSTANCE.insert(level, target.pos(), target.side(), stack.copyWithCount(left));
                }
            }
        }
        return stack.getCount() - left;
    }

    private boolean contains(Storage storage, ItemStack item) {
        boolean[] found = {false};
        ItemTransfer.INSTANCE.forEachStack(
                level,
                storage.pos(),
                storage.side(),
                (stack, count) -> found[0] |= ItemStack.isSameItemSameComponents(stack, item));
        return found[0];
    }
}
