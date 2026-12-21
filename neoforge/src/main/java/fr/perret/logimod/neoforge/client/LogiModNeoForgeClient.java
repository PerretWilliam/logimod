package fr.perret.logimod.neoforge.client;

import com.mojang.blaze3d.vertex.PoseStack;
import fr.perret.logimod.LogiMod;
import fr.perret.logimod.central.client.CentralScreen;
import fr.perret.logimod.chest.client.ChestRenderer;
import fr.perret.logimod.chest.client.ChestScreen;
import fr.perret.logimod.crafting.client.CraftingTableScreen;
import fr.perret.logimod.crafting.client.RecipeModuleScreen;
import fr.perret.logimod.furnace.client.FurnaceRenderer;
import fr.perret.logimod.furnace.client.FurnaceScreen;
import fr.perret.logimod.material.client.MaterialColors;
import fr.perret.logimod.pipe.client.FluidPipeRenderer;
import fr.perret.logimod.registry.ModBlockEntities;
import fr.perret.logimod.registry.ModBlocks;
import fr.perret.logimod.registry.ModItems;
import fr.perret.logimod.registry.ModMenus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

@EventBusSubscriber(modid = LogiMod.MOD_ID, value = Dist.CLIENT)
public final class LogiModNeoForgeClient {
    private LogiModNeoForgeClient() {}

    @SubscribeEvent
    static void onMenuScreens(RegisterMenuScreensEvent event) {
        ModMenus.CHESTS.forEach(type -> event.register(type, ChestScreen::new));
        event.register(ModMenus.FURNACE, FurnaceScreen::new);
        event.register(ModMenus.CENTRAL, CentralScreen::new);
        event.register(ModMenus.CRAFTING_TABLE, CraftingTableScreen::new);
        event.register(ModMenus.RECIPE_MODULE, RecipeModuleScreen::new);
    }

    @SubscribeEvent
    static void onRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ModBlockEntities.CHEST, ChestRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.FURNACE, FurnaceRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.FLUID_PIPE, FluidPipeRenderer::new);
    }

    @SubscribeEvent
    static void onBlockColors(RegisterColorHandlersEvent.Block event) {
        event.register(
                MaterialColors::block,
                ModBlocks.ITEM_PIPE,
                ModBlocks.ITEM_PIPE_BRIDGE,
                ModBlocks.FLUID_PIPE,
                ModBlocks.CENTRAL,
                ModBlocks.CRAFTING_TABLE);
    }

    @SubscribeEvent
    static void onItemColors(RegisterColorHandlersEvent.Item event) {
        event.register(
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
    }

    @SubscribeEvent
    static void onClientExtensions(RegisterClientExtensionsEvent event) {
        event.registerItem(itemRenderer(ChestRenderer::renderItem), ModItems.CHEST);
        event.registerItem(itemRenderer(FurnaceRenderer::renderItem), ModItems.FURNACE);
    }

    @FunctionalInterface
    private interface ItemDrawer {
        void draw(ItemStack stack, PoseStack pose, MultiBufferSource buffers, int light, int overlay);
    }

    private static IClientItemExtensions itemRenderer(ItemDrawer drawer) {
        return new IClientItemExtensions() {
            private BlockEntityWithoutLevelRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) {
                    Minecraft minecraft = Minecraft.getInstance();
                    renderer =
                            new BlockEntityWithoutLevelRenderer(
                                    minecraft.getBlockEntityRenderDispatcher(), minecraft.getEntityModels()) {
                                @Override
                                public void renderByItem(
                                        ItemStack stack,
                                        ItemDisplayContext context,
                                        PoseStack pose,
                                        MultiBufferSource buffers,
                                        int light,
                                        int overlay) {
                                    drawer.draw(stack, pose, buffers, light, overlay);
                                }
                            };
                }
                return renderer;
            }
        };
    }
}
