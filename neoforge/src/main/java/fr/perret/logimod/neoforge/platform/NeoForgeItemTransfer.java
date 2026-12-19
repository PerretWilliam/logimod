package fr.perret.logimod.neoforge.platform;

import fr.perret.logimod.platform.ItemTransfer;
import java.util.function.ObjLongConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import org.jetbrains.annotations.Nullable;

public final class NeoForgeItemTransfer implements ItemTransfer {
    private static @Nullable IItemHandler find(ServerLevel level, BlockPos pos, Direction side) {
        return level.getCapability(Capabilities.ItemHandler.BLOCK, pos, side);
    }

    @Override
    public boolean hasInventory(ServerLevel level, BlockPos pos, Direction side) {
        return find(level, pos, side) != null;
    }

    @Override
    public int move(ServerLevel level, BlockPos from, Direction fromSide, BlockPos to, Direction toSide, int maxItems) {
        IItemHandler source = find(level, from, fromSide);
        IItemHandler target = find(level, to, toSide);
        if (source == null || target == null) {
            return 0;
        }
        int moved = 0;
        for (int slot = 0; slot < source.getSlots() && moved < maxItems; slot++) {
            ItemStack available = source.extractItem(slot, maxItems - moved, true);
            if (available.isEmpty()) {
                continue;
            }
            int accepted = available.getCount()
                    - ItemHandlerHelper.insertItemStacked(target, available, true)
                            .getCount();
            if (accepted <= 0) {
                continue;
            }
            ItemStack taken = source.extractItem(slot, accepted, false);
            int takenCount = taken.getCount();
            ItemStack rest = ItemHandlerHelper.insertItemStacked(target, taken, false);
            moved += takenCount - rest.getCount();
            if (!rest.isEmpty()) {
                // The target accepted less than it announced: give the rest back, or drop it rather than lose it.
                Block.popResource(level, from.relative(fromSide), ItemHandlerHelper.insertItem(source, rest, false));
            }
        }
        return moved;
    }

    @Override
    public void forEachStack(ServerLevel level, BlockPos pos, Direction side, ObjLongConsumer<ItemStack> consumer) {
        IItemHandler inventory = find(level, pos, side);
        int slots = inventory == null ? 0 : inventory.getSlots();
        for (int slot = 0; slot < slots; slot++) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (!stack.isEmpty()) {
                consumer.accept(stack, stack.getCount());
            }
        }
    }

    @Override
    public int extract(ServerLevel level, BlockPos pos, Direction side, ItemStack item, int maxItems) {
        IItemHandler inventory = find(level, pos, side);
        int slots = inventory == null ? 0 : inventory.getSlots();
        int taken = 0;
        for (int slot = 0; slot < slots && taken < maxItems; slot++) {
            if (ItemStack.isSameItemSameComponents(inventory.getStackInSlot(slot), item)) {
                taken += inventory.extractItem(slot, maxItems - taken, false).getCount();
            }
        }
        return taken;
    }

    @Override
    public int insert(ServerLevel level, BlockPos pos, Direction side, ItemStack stack) {
        int count = stack.getCount();
        // Returns the whole stack if there is no inventory.
        return count
                - ItemHandlerHelper.insertItemStacked(find(level, pos, side), stack, false)
                        .getCount();
    }
}
