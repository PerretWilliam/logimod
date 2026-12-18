package fr.perret.logimod.platform;

import java.util.ServiceLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;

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
}
