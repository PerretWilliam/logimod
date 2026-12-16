package fr.perret.logimod.registry;

import fr.perret.logimod.LogiMod;
import fr.perret.logimod.chest.ChestBlock;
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

    private ModBlocks() {}

    public static void register(BiConsumer<ResourceLocation, Block> registry) {
        registry.accept(LogiMod.id("chest"), CHEST);
    }
}
