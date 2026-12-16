package fr.perret.logimod.registry;

import fr.perret.logimod.LogiMod;
import fr.perret.logimod.chest.ChestItem;
import java.util.function.BiConsumer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

public final class ModItems {
    public static final ChestItem CHEST = new ChestItem(ModBlocks.CHEST, new Item.Properties());

    private ModItems() {}

    public static void register(BiConsumer<ResourceLocation, Item> registry) {
        registry.accept(LogiMod.id("chest"), CHEST);
    }
}
