package fr.perret.logimod.fabric.platform;

import fr.perret.logimod.platform.ItemTransfer;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;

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
}
