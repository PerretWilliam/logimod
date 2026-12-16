package fr.perret.logimod.registry;

import fr.perret.logimod.LogiMod;
import fr.perret.logimod.material.Material;
import java.util.Comparator;
import java.util.function.BiConsumer;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;

public final class ModCreativeTabs {
    public static final CreativeModeTab MAIN = CreativeModeTab.builder(CreativeModeTab.Row.TOP, 0)
            .title(Component.translatable("itemGroup.logimod"))
            .icon(() -> new ItemStack(ModItems.CHEST))
            // One chest per material of the current world's data packs that defines a chest.
            .displayItems((parameters, output) -> parameters
                    .holders()
                    .lookup(Material.REGISTRY)
                    .ifPresent(materials -> materials
                            .listElements()
                            .filter(material -> material.value().chest().isPresent())
                            // Smallest chest first, then by id.
                            .sorted(Comparator.comparingInt((Holder.Reference<Material> material) -> material.value()
                                            .chest()
                                            .orElseThrow()
                                            .slots())
                                    .thenComparing(material -> material.key().location()))
                            .map(Holder.Reference::key)
                            .forEach(material -> {
                                ItemStack stack = new ItemStack(ModItems.CHEST);
                                stack.set(ModComponents.MATERIAL, material);
                                output.accept(stack);
                            })))
            .build();

    private ModCreativeTabs() {}

    public static void register(BiConsumer<ResourceLocation, CreativeModeTab> registry) {
        registry.accept(LogiMod.id("main"), MAIN);
    }
}
