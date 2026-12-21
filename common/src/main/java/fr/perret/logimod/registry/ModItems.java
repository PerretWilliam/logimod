package fr.perret.logimod.registry;

import fr.perret.logimod.LogiMod;
import fr.perret.logimod.chest.ChestModuleItem;
import fr.perret.logimod.chest.ChestUpgradeItem;
import fr.perret.logimod.chest.FilterModuleItem;
import fr.perret.logimod.chest.LinkingToolItem;
import fr.perret.logimod.crafting.RecipeModuleItem;
import fr.perret.logimod.furnace.FurnaceModuleItem;
import fr.perret.logimod.furnace.FurnaceModuleType;
import fr.perret.logimod.material.MaterialBlockItem;
import java.util.function.BiConsumer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

public final class ModItems {
    public static final MaterialBlockItem CHEST = new MaterialBlockItem(ModBlocks.CHEST, new Item.Properties());
    public static final MaterialBlockItem ITEM_PIPE = new MaterialBlockItem(ModBlocks.ITEM_PIPE, new Item.Properties());
    public static final MaterialBlockItem ITEM_PIPE_BRIDGE =
            new MaterialBlockItem(ModBlocks.ITEM_PIPE_BRIDGE, new Item.Properties());
    public static final MaterialBlockItem FLUID_PIPE =
            new MaterialBlockItem(ModBlocks.FLUID_PIPE, new Item.Properties());
    /** Configures pipes through its tag, like the wrenches of other mods. */
    public static final Item WRENCH = new Item(new Item.Properties().stacksTo(1));

    public static final MaterialBlockItem FURNACE = new MaterialBlockItem(ModBlocks.FURNACE, new Item.Properties());
    public static final FurnaceModuleItem SPEED_MODULE = module(FurnaceModuleType.SPEED);
    public static final FurnaceModuleItem EFFICIENCY_MODULE = module(FurnaceModuleType.EFFICIENCY);
    public static final FurnaceModuleItem DUPLICATION_MODULE = module(FurnaceModuleType.DUPLICATION);
    public static final FurnaceModuleItem LAVA_MODULE = module(FurnaceModuleType.LAVA);

    public static final ChestModuleItem SORTING_MODULE = new ChestModuleItem(new Item.Properties());
    public static final FilterModuleItem FILTER_MODULE = new FilterModuleItem(new Item.Properties());
    public static final ChestModuleItem COMPACTING_MODULE = new ChestModuleItem(new Item.Properties());

    public static final LinkingToolItem LINKING_TOOL = new LinkingToolItem(new Item.Properties().stacksTo(16));

    public static final ChestUpgradeItem CHEST_UPGRADE = new ChestUpgradeItem(new Item.Properties());

    public static final MaterialBlockItem CENTRAL = new MaterialBlockItem(ModBlocks.CENTRAL, new Item.Properties());
    public static final ChestModuleItem FURNACE_MONITOR_MODULE = new ChestModuleItem(new Item.Properties());

    public static final ChestModuleItem AUTO_CRAFT_MODULE = new ChestModuleItem(new Item.Properties());

    public static final MaterialBlockItem CRAFTING_TABLE =
            new MaterialBlockItem(ModBlocks.CRAFTING_TABLE, new Item.Properties());
    public static final RecipeModuleItem RECIPE_MODULE = new RecipeModuleItem(new Item.Properties());

    private ModItems() {}

    private static FurnaceModuleItem module(FurnaceModuleType type) {
        return new FurnaceModuleItem(type, new Item.Properties());
    }

    public static void register(BiConsumer<ResourceLocation, Item> registry) {
        registry.accept(LogiMod.id("chest"), CHEST);
        registry.accept(LogiMod.id("item_pipe"), ITEM_PIPE);
        registry.accept(LogiMod.id("item_pipe_bridge"), ITEM_PIPE_BRIDGE);
        registry.accept(LogiMod.id("wrench"), WRENCH);
        registry.accept(LogiMod.id("furnace"), FURNACE);
        registry.accept(LogiMod.id("speed_module"), SPEED_MODULE);
        registry.accept(LogiMod.id("efficiency_module"), EFFICIENCY_MODULE);
        registry.accept(LogiMod.id("duplication_module"), DUPLICATION_MODULE);
        registry.accept(LogiMod.id("lava_module"), LAVA_MODULE);
        registry.accept(LogiMod.id("fluid_pipe"), FLUID_PIPE);
        registry.accept(LogiMod.id("sorting_module"), SORTING_MODULE);
        registry.accept(LogiMod.id("filter_module"), FILTER_MODULE);
        registry.accept(LogiMod.id("compacting_module"), COMPACTING_MODULE);
        registry.accept(LogiMod.id("linking_tool"), LINKING_TOOL);
        registry.accept(LogiMod.id("chest_upgrade"), CHEST_UPGRADE);
        registry.accept(LogiMod.id("central"), CENTRAL);
        registry.accept(LogiMod.id("furnace_monitor_module"), FURNACE_MONITOR_MODULE);
        registry.accept(LogiMod.id("auto_craft_module"), AUTO_CRAFT_MODULE);
        registry.accept(LogiMod.id("crafting_table"), CRAFTING_TABLE);
        registry.accept(LogiMod.id("recipe_module"), RECIPE_MODULE);
    }
}
