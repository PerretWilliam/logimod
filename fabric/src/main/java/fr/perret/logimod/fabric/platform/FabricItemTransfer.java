package fr.perret.logimod.fabric.platform;

import fr.perret.logimod.platform.ItemTransfer;
import java.util.function.ObjLongConsumer;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageUtil;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;

public final class FabricItemTransfer implements ItemTransfer {
    @Override
    public boolean hasInventory(ServerLevel level, BlockPos pos, Direction side) {
        return ItemStorage.SIDED.find(level, pos, side) != null;
    }

    @Override
    public int move(ServerLevel level, BlockPos from, Direction fromSide, BlockPos to, Direction toSide, int maxItems) {
        return (int) StorageUtil.move(
                ItemStorage.SIDED.find(level, from, fromSide),
                ItemStorage.SIDED.find(level, to, toSide),
                item -> true,
                maxItems,
                null);
    }

    @Override
    public void forEachStack(ServerLevel level, BlockPos pos, Direction side, ObjLongConsumer<ItemStack> consumer) {
        Storage<ItemVariant> inventory = ItemStorage.SIDED.find(level, pos, side);
        if (inventory != null) {
            for (StorageView<ItemVariant> view : inventory.nonEmptyViews()) {
                consumer.accept(view.getResource().toStack(), view.getAmount());
            }
        }
    }

    @Override
    public int extract(ServerLevel level, BlockPos pos, Direction side, ItemStack item, int maxItems) {
        Storage<ItemVariant> inventory = ItemStorage.SIDED.find(level, pos, side);
        if (inventory == null || maxItems <= 0) {
            return 0;
        }
        try (Transaction transaction = Transaction.openOuter()) {
            int taken = (int) inventory.extract(ItemVariant.of(item), maxItems, transaction);
            transaction.commit();
            return taken;
        }
    }

    @Override
    public int insert(ServerLevel level, BlockPos pos, Direction side, ItemStack stack) {
        Storage<ItemVariant> inventory = ItemStorage.SIDED.find(level, pos, side);
        if (inventory == null || stack.isEmpty()) {
            return 0;
        }
        try (Transaction transaction = Transaction.openOuter()) {
            int put = (int)
                    StorageUtil.tryInsertStacking(inventory, ItemVariant.of(stack), stack.getCount(), transaction);
            transaction.commit();
            return put;
        }
    }
}
