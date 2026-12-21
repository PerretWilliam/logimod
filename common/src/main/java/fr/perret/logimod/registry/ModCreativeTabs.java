package fr.perret.logimod.registry;

import fr.perret.logimod.LogiMod;
import fr.perret.logimod.material.Material;
import fr.perret.logimod.pipe.PipeSpeed;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.ToIntFunction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class ModCreativeTabs {
    public static final CreativeModeTab MAIN = CreativeModeTab.builder(CreativeModeTab.Row.TOP, 0)
            .title(Component.translatable("itemGroup.logimod"))
            .icon(() -> new ItemStack(ModItems.CHEST))
            // One item per material of the current world's data packs that defines the section.
            .displayItems((parameters, output) -> {
                parameters.holders().lookup(Material.REGISTRY).ifPresent(materials -> {
                    // Smallest chest and slowest pipe first.
                    accept(output, materials, ModItems.CHEST, Material::chest, Material.Chest::slots);
                    accept(
                            output,
                            materials,
                            ModItems.CHEST_UPGRADE,
                            material -> material.chest()
                                    .filter(chest -> !chest.upgradesFrom().isEmpty()),
                            Material.Chest::slots);
                    accept(output, materials, ModItems.ITEM_PIPE, Material::pipe, PipeSpeed::amountPerOp);
                    accept(output, materials, ModItems.ITEM_PIPE_BRIDGE, Material::pipe, PipeSpeed::amountPerOp);
                    accept(
                            output,
                            materials,
                            ModItems.FLUID_PIPE,
                            Material::fluidPipe,
                            speed -> 1000 - speed.intervalTicks());
                    accept(output, materials, ModItems.FURNACE, Material::furnace, furnace ->
                            (int) (furnace.speed() * 100));
                    accept(output, materials, ModItems.CENTRAL, Material::central, Material.Central::inventories);
                    accept(
                            output,
                            materials,
                            ModItems.CRAFTING_TABLE,
                            Material::craftingTable,
                            Material.CraftingTable::recipes);
                    for (var module : List.of(
                            ModItems.SPEED_MODULE,
                            ModItems.EFFICIENCY_MODULE,
                            ModItems.DUPLICATION_MODULE,
                            ModItems.LAVA_MODULE)) {
                        accept(
                                output,
                                materials,
                                module,
                                material -> Optional.ofNullable(
                                        material.furnaceModules().get(module.type())),
                                // The strongest effect: modules of one type only differ by it.
                                effect -> (int) (effect.lavaCapacity()
                                        + 100
                                                * (Math.max(effect.speed(), effect.fuelMultiplier())
                                                        + effect.duplication())));
                    }
                });
                output.accept(ModItems.SORTING_MODULE);
                output.accept(ModItems.FILTER_MODULE);
                output.accept(ModItems.COMPACTING_MODULE);
                output.accept(ModItems.FURNACE_MONITOR_MODULE);
                output.accept(ModItems.AUTO_CRAFT_MODULE);
                output.accept(ModItems.RECIPE_MODULE);
                output.accept(ModItems.WRENCH);
                output.accept(ModItems.LINKING_TOOL);
            })
            .build();

    private ModCreativeTabs() {}

    /** Adds the item in every material that has the section, sorted by the given value then by id. */
    private static <T> void accept(
            CreativeModeTab.Output output,
            HolderLookup<Material> materials,
            Item item,
            Function<Material, Optional<T>> section,
            ToIntFunction<T> order) {
        materials
                .listElements()
                .filter(material -> section.apply(material.value()).isPresent())
                .sorted(Comparator.comparingInt((Holder.Reference<Material> material) ->
                                order.applyAsInt(section.apply(material.value()).orElseThrow()))
                        .thenComparing(material -> material.key().location()))
                .forEach(material -> {
                    ItemStack stack = new ItemStack(item);
                    stack.set(ModComponents.MATERIAL, material.key());
                    output.accept(stack);
                });
    }

    public static void register(BiConsumer<ResourceLocation, CreativeModeTab> registry) {
        registry.accept(LogiMod.id("main"), MAIN);
    }
}
