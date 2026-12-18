package fr.perret.logimod.fabric.client;

import fr.perret.logimod.chest.client.ChestRenderer;
import fr.perret.logimod.chest.client.ChestScreen;
import fr.perret.logimod.pipe.client.PipeColors;
import fr.perret.logimod.registry.ModBlockEntities;
import fr.perret.logimod.registry.ModBlocks;
import fr.perret.logimod.registry.ModItems;
import fr.perret.logimod.registry.ModMenus;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;
import net.minecraft.client.gui.screens.MenuScreens;

public final class LogiModFabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ModMenus.CHESTS.forEach(type -> MenuScreens.register(type, ChestScreen::new));
        BlockEntityRendererRegistry.register(ModBlockEntities.CHEST, ChestRenderer::new);
        ColorProviderRegistry.BLOCK.register(PipeColors::block, ModBlocks.ITEM_PIPE, ModBlocks.ITEM_PIPE_BRIDGE);
        ColorProviderRegistry.ITEM.register(PipeColors::item, ModItems.ITEM_PIPE, ModItems.ITEM_PIPE_BRIDGE);
        BuiltinItemRendererRegistry.INSTANCE.register(
                ModItems.CHEST,
                (stack, context, pose, buffers, light, overlay) ->
                        ChestRenderer.renderItem(stack, pose, buffers, light, overlay));
    }
}
