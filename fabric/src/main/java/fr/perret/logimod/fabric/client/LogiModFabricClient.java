package fr.perret.logimod.fabric.client;

import fr.perret.logimod.central.client.CentralScreen;
import fr.perret.logimod.chest.client.ChestRenderer;
import fr.perret.logimod.chest.client.ChestScreen;
import fr.perret.logimod.crafting.client.CraftingTableScreen;
import fr.perret.logimod.crafting.client.RecipeModuleScreen;
import fr.perret.logimod.furnace.client.FurnaceRenderer;
import fr.perret.logimod.furnace.client.FurnaceScreen;
import fr.perret.logimod.material.client.MaterialColors;
import fr.perret.logimod.network.CentralUpdatePayload;
import fr.perret.logimod.pipe.client.FluidPipeRenderer;
import fr.perret.logimod.registry.ModBlockEntities;
import fr.perret.logimod.registry.ModBlocks;
import fr.perret.logimod.registry.ModItems;
import fr.perret.logimod.registry.ModMenus;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.RenderType;

public final class LogiModFabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ModMenus.CHESTS.forEach(type -> MenuScreens.register(type, ChestScreen::new));
        MenuScreens.register(ModMenus.FURNACE, FurnaceScreen::new);
        MenuScreens.register(ModMenus.CENTRAL, CentralScreen::new);
        MenuScreens.register(ModMenus.CRAFTING_TABLE, CraftingTableScreen::new);
        MenuScreens.register(ModMenus.RECIPE_MODULE, RecipeModuleScreen::new);
        ClientPlayNetworking.registerGlobalReceiver(
                CentralUpdatePayload.TYPE, (payload, context) -> payload.handle(context.player()));
        BlockEntityRendererRegistry.register(ModBlockEntities.CHEST, ChestRenderer::new);
        BlockEntityRendererRegistry.register(ModBlockEntities.FURNACE, FurnaceRenderer::new);
        BlockEntityRendererRegistry.register(ModBlockEntities.FLUID_PIPE, FluidPipeRenderer::new);
        // On NeoForge, the model itself asks for it.
        BlockRenderLayerMap.INSTANCE.putBlocks(
                RenderType.cutout(), ModBlocks.FLUID_PIPE, ModBlocks.CENTRAL, ModBlocks.CRAFTING_TABLE);
        ColorProviderRegistry.BLOCK.register(
                MaterialColors::block,
                ModBlocks.ITEM_PIPE,
                ModBlocks.ITEM_PIPE_BRIDGE,
                ModBlocks.FLUID_PIPE,
                ModBlocks.CENTRAL,
                ModBlocks.CRAFTING_TABLE);
        ColorProviderRegistry.ITEM.register(
                MaterialColors::item,
                ModItems.ITEM_PIPE,
                ModItems.ITEM_PIPE_BRIDGE,
                ModItems.FLUID_PIPE,
                ModItems.CENTRAL,
                ModItems.CRAFTING_TABLE,
                ModItems.CHEST_UPGRADE,
                ModItems.SPEED_MODULE,
                ModItems.EFFICIENCY_MODULE,
                ModItems.DUPLICATION_MODULE,
                ModItems.LAVA_MODULE);
        BuiltinItemRendererRegistry.INSTANCE.register(
                ModItems.CHEST,
                (stack, context, pose, buffers, light, overlay) ->
                        ChestRenderer.renderItem(stack, pose, buffers, light, overlay));
        BuiltinItemRendererRegistry.INSTANCE.register(
                ModItems.FURNACE,
                (stack, context, pose, buffers, light, overlay) ->
                        FurnaceRenderer.renderItem(stack, pose, buffers, light, overlay));
    }
}
