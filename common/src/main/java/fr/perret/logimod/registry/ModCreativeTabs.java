package fr.perret.logimod.registry;

import fr.perret.logimod.LogiMod;
import fr.perret.logimod.material.Material;
import java.util.Comparator;
import java.util.function.BiConsumer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;

public final class ModCreativeTabs {
    public static final CreativeModeTab MAIN = CreativeModeTab.builder(CreativeModeTab.Row.TOP, 0)
            .title(Component.translatable("itemGroup.logimod"))
            .icon(() -> new ItemStack(ModItems.MATERIAL_TEST_BLOCK))
            // One stack per material loaded from the data packs of the current world.
            .displayItems((parameters, output) -> parameters
                    .holders()
                    .lookup(Material.REGISTRY)
                    .ifPresent(materials -> materials
                            .listElementIds()
                            .sorted(Comparator.comparing(ResourceKey::location))
                            .forEach(material -> {
                                ItemStack stack = new ItemStack(ModItems.MATERIAL_TEST_BLOCK);
                                stack.set(ModComponents.MATERIAL, material);
                                output.accept(stack);
                            })))
            .build();

    private ModCreativeTabs() {}

    public static void register(BiConsumer<ResourceLocation, CreativeModeTab> registry) {
        registry.accept(LogiMod.id("main"), MAIN);
    }
}
