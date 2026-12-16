package fr.perret.logimod.registry;

import fr.perret.logimod.LogiMod;
import fr.perret.logimod.material.MaterialTestBlock;
import java.util.function.BiConsumer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;

/** Fields are created on first access, which must happen while the block registry accepts entries. */
public final class ModBlocks {
    public static final MaterialTestBlock MATERIAL_TEST_BLOCK =
            new MaterialTestBlock(BlockBehaviour.Properties.of().strength(2.0F));

    private ModBlocks() {}

    public static void register(BiConsumer<ResourceLocation, Block> registry) {
        registry.accept(LogiMod.id("material_test_block"), MATERIAL_TEST_BLOCK);
    }
}
