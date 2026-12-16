package fr.perret.logimod.fabric.client;

import fr.perret.logimod.chest.client.ChestScreen;
import fr.perret.logimod.material.client.MaterialColors;
import fr.perret.logimod.registry.ModBlocks;
import fr.perret.logimod.registry.ModItems;
import fr.perret.logimod.registry.ModMenus;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;
import net.minecraft.client.gui.screens.MenuScreens;

public final class LogiModFabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ColorProviderRegistry.BLOCK.register(MaterialColors::block, ModBlocks.CHEST);
        ColorProviderRegistry.ITEM.register(MaterialColors::item, ModItems.CHEST);
        ModMenus.CHESTS.forEach(type -> MenuScreens.register(type, ChestScreen::new));
    }
}
