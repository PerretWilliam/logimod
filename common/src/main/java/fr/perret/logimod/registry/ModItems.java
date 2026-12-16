package fr.perret.logimod.registry;

import fr.perret.logimod.LogiMod;
import java.util.function.BiConsumer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;

public final class ModItems {
    public static final BlockItem MATERIAL_TEST_BLOCK =
            new BlockItem(ModBlocks.MATERIAL_TEST_BLOCK, new Item.Properties());

    private ModItems() {}

    public static void register(BiConsumer<ResourceLocation, Item> registry) {
        registry.accept(LogiMod.id("material_test_block"), MATERIAL_TEST_BLOCK);
    }
}
