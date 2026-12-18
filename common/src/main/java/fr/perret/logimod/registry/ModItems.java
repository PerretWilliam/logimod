package fr.perret.logimod.registry;

import fr.perret.logimod.LogiMod;
import fr.perret.logimod.material.MaterialBlockItem;
import java.util.function.BiConsumer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

public final class ModItems {
    public static final MaterialBlockItem CHEST = new MaterialBlockItem(ModBlocks.CHEST, new Item.Properties());
    public static final MaterialBlockItem ITEM_PIPE = new MaterialBlockItem(ModBlocks.ITEM_PIPE, new Item.Properties());
    public static final MaterialBlockItem ITEM_PIPE_BRIDGE =
            new MaterialBlockItem(ModBlocks.ITEM_PIPE_BRIDGE, new Item.Properties());
    /** Configures pipes through its tag, like the wrenches of other mods. */
    public static final Item WRENCH = new Item(new Item.Properties().stacksTo(1));

    private ModItems() {}

    public static void register(BiConsumer<ResourceLocation, Item> registry) {
        registry.accept(LogiMod.id("chest"), CHEST);
        registry.accept(LogiMod.id("item_pipe"), ITEM_PIPE);
        registry.accept(LogiMod.id("item_pipe_bridge"), ITEM_PIPE_BRIDGE);
        registry.accept(LogiMod.id("wrench"), WRENCH);
    }
}
