package fr.perret.logimod.neoforge.client;

import fr.perret.logimod.LogiMod;
import fr.perret.logimod.material.client.MaterialColors;
import fr.perret.logimod.registry.ModBlocks;
import fr.perret.logimod.registry.ModItems;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

@EventBusSubscriber(modid = LogiMod.MOD_ID, value = Dist.CLIENT)
public final class LogiModNeoForgeClient {
    private LogiModNeoForgeClient() {}

    @SubscribeEvent
    static void onBlockColors(RegisterColorHandlersEvent.Block event) {
        event.register(MaterialColors::block, ModBlocks.MATERIAL_TEST_BLOCK);
    }

    @SubscribeEvent
    static void onItemColors(RegisterColorHandlersEvent.Item event) {
        event.register(MaterialColors::item, ModItems.MATERIAL_TEST_BLOCK);
    }
}
