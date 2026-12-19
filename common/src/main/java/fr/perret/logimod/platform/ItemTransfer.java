package fr.perret.logimod.platform;

import java.util.ServiceLoader;
import java.util.function.ObjLongConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;

/**
 * Access to the inventories of any mod, through the API of the loader: item handler capability on NeoForge, Transfer API
 * on Fabric.
 *
 * <p>Callers must check that the positions are loaded: a lookup in an unloaded chunk would load it.
 */
public interface ItemTransfer {
    ItemTransfer INSTANCE = ServiceLoader.load(ItemTransfer.class, ItemTransfer.class.getClassLoader())
            .findFirst()
            .orElseThrow(() -> new IllegalStateException("No ItemTransfer implementation for this loader"));

    /** Whether the block exposes an inventory on this side. */
    boolean hasInventory(ServerLevel level, BlockPos pos, Direction side);

    /**
     * Moves up to {@code maxItems} items between two inventories, each accessed through one of its sides. Never loses or
     * duplicates items.
     *
     * @return the number of items moved, 0 if either inventory is missing
     */
    int move(ServerLevel level, BlockPos from, Direction fromSide, BlockPos to, Direction toSide, int maxItems);

    /**
     * Gives every stack of an inventory and how many items it holds. The stacks must not be changed or kept. The same
     * item may come several times.
     */
    void forEachStack(ServerLevel level, BlockPos pos, Direction side, ObjLongConsumer<ItemStack> consumer);

    /**
     * Takes up to {@code maxItems} items with the same components as {@code item}.
     *
     * @return the number of items taken, 0 if there is no inventory
     */
    int extract(ServerLevel level, BlockPos pos, Direction side, ItemStack item, int maxItems);

    /**
     * Puts as much of a stack as possible into an inventory. The stack may be changed.
     *
     * @return the number of items put, 0 if there is no inventory
     */
    int insert(ServerLevel level, BlockPos pos, Direction side, ItemStack stack);
}
