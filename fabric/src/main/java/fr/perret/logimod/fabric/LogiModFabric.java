package fr.perret.logimod.fabric;

import fr.perret.logimod.fabric.platform.LavaTankStorage;
import fr.perret.logimod.material.Material;
import fr.perret.logimod.registry.ModBlockEntities;
import fr.perret.logimod.registry.ModBlocks;
import fr.perret.logimod.registry.ModComponents;
import fr.perret.logimod.registry.ModCreativeTabs;
import fr.perret.logimod.registry.ModItems;
import fr.perret.logimod.registry.ModMenus;
import fr.perret.logimod.registry.ModRecipes;
import java.util.function.BiConsumer;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.registry.DynamicRegistries;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

public final class LogiModFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        DynamicRegistries.registerSynced(Material.REGISTRY, Material.CODEC);
        ModComponents.register(into(BuiltInRegistries.DATA_COMPONENT_TYPE));
        ModBlocks.register(into(BuiltInRegistries.BLOCK));
        ModItems.register(into(BuiltInRegistries.ITEM));
        ModBlockEntities.register(into(BuiltInRegistries.BLOCK_ENTITY_TYPE));
        ModMenus.register(into(BuiltInRegistries.MENU));
        ModRecipes.register(into(BuiltInRegistries.RECIPE_SERIALIZER));
        FluidStorage.SIDED.registerForBlockEntity(
                (furnace, side) -> new LavaTankStorage(furnace), ModBlockEntities.FURNACE);
        ModCreativeTabs.register(into(BuiltInRegistries.CREATIVE_MODE_TAB));
    }

    private static <T> BiConsumer<ResourceLocation, T> into(Registry<T> registry) {
        return (id, value) -> Registry.register(registry, id, value);
    }
}
