package fr.perret.logimod.pipe;

import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Lets pipes cross without mixing: an item entering by a face leaves by the opposite one. Only connects to pipes, and
 * counts as two blocks of distance.
 */
public class ItemPipeBridgeBlock extends ItemPipeBlock {
    public static final MapCodec<ItemPipeBridgeBlock> CODEC = simpleCodec(ItemPipeBridgeBlock::new);
    private static final List<EnumProperty<PipeConnection>> CONNECTIONS =
            properties(PipeConnection.NONE, PipeConnection.PIPE);
    private static final VoxelShape[] SHAPES = shapes(4.0);

    public ItemPipeBridgeBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected List<EnumProperty<PipeConnection>> connections() {
        return CONNECTIONS;
    }

    @Override
    protected VoxelShape[] shapes() {
        return SHAPES;
    }

    @Override
    public boolean isBridge() {
        return true;
    }
}
