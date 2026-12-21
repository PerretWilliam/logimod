package fr.perret.logimod.registry;

import fr.perret.logimod.LogiMod;
import fr.perret.logimod.central.CentralBlock;
import fr.perret.logimod.chest.ChestBlock;
import fr.perret.logimod.crafting.CraftingTableBlock;
import fr.perret.logimod.furnace.FurnaceBlock;
import fr.perret.logimod.pipe.FluidPipeBlock;
import fr.perret.logimod.pipe.ItemPipeBlock;
import fr.perret.logimod.pipe.ItemPipeBridgeBlock;
import java.util.function.BiConsumer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;

/** Fields are created on first access, which must happen while the block registry accepts entries. */
public final class ModBlocks {
    /** The mining time comes from the material; the strength here only sets the explosion resistance. */
    public static final ChestBlock CHEST = new ChestBlock(
            BlockBehaviour.Properties.of().strength(2.5F).sound(SoundType.WOOD).noOcclusion());

    public static final ItemPipeBlock ITEM_PIPE = new ItemPipeBlock(pipe());
    public static final ItemPipeBridgeBlock ITEM_PIPE_BRIDGE = new ItemPipeBridgeBlock(pipe());

    public static final FluidPipeBlock FLUID_PIPE = new FluidPipeBlock(pipe());

    public static final FurnaceBlock FURNACE = new FurnaceBlock(BlockBehaviour.Properties.of()
            .strength(3.5F)
            .sound(SoundType.METAL)
            .lightLevel(state -> state.getValue(FurnaceBlock.LIT) ? 13 : 0));

    public static final CentralBlock CENTRAL =
            new CentralBlock(BlockBehaviour.Properties.of().strength(3.5F).sound(SoundType.METAL));

    public static final CraftingTableBlock CRAFTING_TABLE =
            new CraftingTableBlock(BlockBehaviour.Properties.of().strength(3.5F).sound(SoundType.METAL));

    private ModBlocks() {}

    private static BlockBehaviour.Properties pipe() {
        return BlockBehaviour.Properties.of()
                .strength(2.0F)
                .sound(SoundType.COPPER)
                .noOcclusion();
    }

    public static void register(BiConsumer<ResourceLocation, Block> registry) {
        registry.accept(LogiMod.id("chest"), CHEST);
        registry.accept(LogiMod.id("item_pipe"), ITEM_PIPE);
        registry.accept(LogiMod.id("item_pipe_bridge"), ITEM_PIPE_BRIDGE);
        registry.accept(LogiMod.id("fluid_pipe"), FLUID_PIPE);
        registry.accept(LogiMod.id("furnace"), FURNACE);
        registry.accept(LogiMod.id("central"), CENTRAL);
        registry.accept(LogiMod.id("crafting_table"), CRAFTING_TABLE);
    }
}
