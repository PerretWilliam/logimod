package fr.perret.logimod.pipe;

import com.mojang.serialization.MapCodec;
import fr.perret.logimod.central.CentralBlock;
import fr.perret.logimod.platform.ItemTransfer;
import fr.perret.logimod.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** Moves items between inventories. */
public class ItemPipeBlock extends PipeBlock {
    public static final MapCodec<ItemPipeBlock> CODEC = simpleCodec(ItemPipeBlock::new);

    public ItemPipeBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected boolean connectsTo(Block other) {
        return other instanceof ItemPipeBlock || other instanceof CentralBlock && !isBridge();
    }

    @Override
    protected boolean hasStorage(ServerLevel level, BlockPos pos, Direction side) {
        return ItemTransfer.INSTANCE.hasInventory(level, pos, side);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ItemPipeBlockEntity(pos, state);
    }

    /** Only the pipes that take items from an inventory tick. */
    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide || faces(state, PipeConnection.INPUT) == 0
                ? null
                : createTickerHelper(type, ModBlockEntities.ITEM_PIPE, ItemPipeBlockEntity::serverTick);
    }
}
