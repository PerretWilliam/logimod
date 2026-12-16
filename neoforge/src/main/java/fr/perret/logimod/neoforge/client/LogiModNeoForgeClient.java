package fr.perret.logimod.neoforge.client;

import fr.perret.logimod.LogiMod;
import fr.perret.logimod.chest.client.ChestScreen;
import fr.perret.logimod.material.client.MaterialColors;
import fr.perret.logimod.registry.ModBlocks;
import fr.perret.logimod.registry.ModItems;
import fr.perret.logimod.registry.ModMenus;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid = LogiMod.MOD_ID, value = Dist.CLIENT)
public final class LogiModNeoForgeClient {
    private LogiModNeoForgeClient() {}

    @SubscribeEvent
    static void onBlockColors(RegisterColorHandlersEvent.Block event) {
        event.register(MaterialColors::block, ModBlocks.CHEST);
    }

    @SubscribeEvent
    static void onItemColors(RegisterColorHandlersEvent.Item event) {
        event.register(MaterialColors::item, ModItems.CHEST);
    }

    @SubscribeEvent
    static void onMenuScreens(RegisterMenuScreensEvent event) {
        ModMenus.CHESTS.forEach(type -> event.register(type, ChestScreen::new));
    }
}
