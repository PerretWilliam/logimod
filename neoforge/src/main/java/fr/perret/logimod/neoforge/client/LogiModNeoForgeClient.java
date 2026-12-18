package fr.perret.logimod.neoforge.client;

import com.mojang.blaze3d.vertex.PoseStack;
import fr.perret.logimod.LogiMod;
import fr.perret.logimod.chest.client.ChestRenderer;
import fr.perret.logimod.chest.client.ChestScreen;
import fr.perret.logimod.pipe.client.PipeColors;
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
    }

    @SubscribeEvent
    static void onRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ModBlockEntities.CHEST, ChestRenderer::new);
    }

    @SubscribeEvent
    static void onBlockColors(RegisterColorHandlersEvent.Block event) {
        event.register(PipeColors::block, ModBlocks.ITEM_PIPE, ModBlocks.ITEM_PIPE_BRIDGE);
    }

    @SubscribeEvent
    static void onItemColors(RegisterColorHandlersEvent.Item event) {
        event.register(PipeColors::item, ModItems.ITEM_PIPE, ModItems.ITEM_PIPE_BRIDGE);
    }

    @SubscribeEvent
    static void onClientExtensions(RegisterClientExtensionsEvent event) {
        event.registerItem(
                new IClientItemExtensions() {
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
                                            ChestRenderer.renderItem(stack, pose, buffers, light, overlay);
                                        }
                                    };
                        }
                        return renderer;
                    }
                },
                ModItems.CHEST);
    }
}
