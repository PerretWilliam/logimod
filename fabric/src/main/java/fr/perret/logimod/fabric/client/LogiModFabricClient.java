package fr.perret.logimod.fabric.client;

import fr.perret.logimod.material.client.MaterialColors;
import fr.perret.logimod.registry.ModBlocks;
import fr.perret.logimod.registry.ModItems;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;

public final class LogiModFabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ColorProviderRegistry.BLOCK.register(MaterialColors::block, ModBlocks.MATERIAL_TEST_BLOCK);
        ColorProviderRegistry.ITEM.register(MaterialColors::item, ModItems.MATERIAL_TEST_BLOCK);
    }
}
