package fr.perret.logimod.neoforge;

import fr.perret.logimod.LogiMod;
import fr.perret.logimod.central.CentralGameTests;
import fr.perret.logimod.chest.ChestGameTests;
import fr.perret.logimod.crafting.CraftingTableGameTests;
import fr.perret.logimod.furnace.FurnaceGameTests;
import fr.perret.logimod.material.Material;
import fr.perret.logimod.material.MaterialGameTests;
import fr.perret.logimod.neoforge.datagen.ModDataGen;
import fr.perret.logimod.neoforge.gametest.CommonGameTests;
import fr.perret.logimod.neoforge.platform.LavaTankHandler;
import fr.perret.logimod.network.CentralActionPayload;
import fr.perret.logimod.network.CentralUpdatePayload;
import fr.perret.logimod.pipe.FluidPipeGameTests;
import fr.perret.logimod.pipe.ItemPipeGameTests;
import fr.perret.logimod.registry.ModBlockEntities;
import fr.perret.logimod.registry.ModBlocks;
import fr.perret.logimod.registry.ModComponents;
import fr.perret.logimod.registry.ModCreativeTabs;
import fr.perret.logimod.registry.ModItems;
import fr.perret.logimod.registry.ModMenus;
import fr.perret.logimod.registry.ModRecipes;
import net.minecraft.core.registries.Registries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.data.event.GatherDataEvent;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.items.wrapper.SidedInvWrapper;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DataPackRegistryEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

@Mod(LogiMod.MOD_ID)
public final class LogiModNeoForge {
    public LogiModNeoForge(IEventBus modBus) {
        modBus.addListener(
                DataPackRegistryEvent.NewRegistry.class,
                event -> event.dataPackRegistry(Material.REGISTRY, Material.CODEC, Material.CODEC));
        modBus.addListener(RegisterEvent.class, LogiModNeoForge::register);
        // Vanilla hoppers read the container itself; pipes, ours and those of other mods, look for this capability.
        modBus.addListener(RegisterCapabilitiesEvent.class, event -> {
            event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ModBlockEntities.CHEST, SidedInvWrapper::new);
            event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ModBlockEntities.FURNACE, SidedInvWrapper::new);
            event.registerBlockEntity(
                    Capabilities.ItemHandler.BLOCK, ModBlockEntities.CRAFTING_TABLE, SidedInvWrapper::new);
            event.registerBlockEntity(
                    Capabilities.FluidHandler.BLOCK,
                    ModBlockEntities.FURNACE,
                    (furnace, side) -> new LavaTankHandler(furnace));
        });
        modBus.addListener(
                RegisterPayloadHandlersEvent.class,
                event -> event.registrar("1")
                        .playToClient(
                                CentralUpdatePayload.TYPE,
                                CentralUpdatePayload.STREAM_CODEC,
                                (payload, context) -> payload.handle(context.player()))
                        .playToServer(
                                CentralActionPayload.TYPE,
                                CentralActionPayload.STREAM_CODEC,
                                (payload, context) -> payload.handle(context.player())));
        modBus.addListener(RegisterGameTestsEvent.class, event -> {
            CommonGameTests.register(MaterialGameTests.class);
            CommonGameTests.register(ChestGameTests.class);
            CommonGameTests.register(ItemPipeGameTests.class);
            CommonGameTests.register(FluidPipeGameTests.class);
            CommonGameTests.register(FurnaceGameTests.class);
            CommonGameTests.register(CentralGameTests.class);
            CommonGameTests.register(CraftingTableGameTests.class);
        });
        modBus.addListener(GatherDataEvent.class, ModDataGen::gather);
    }

    private static void register(RegisterEvent event) {
        event.register(Registries.DATA_COMPONENT_TYPE, helper -> ModComponents.register(helper::register));
        event.register(Registries.BLOCK, helper -> ModBlocks.register(helper::register));
        event.register(Registries.ITEM, helper -> ModItems.register(helper::register));
        event.register(Registries.BLOCK_ENTITY_TYPE, helper -> ModBlockEntities.register(helper::register));
        event.register(Registries.MENU, helper -> ModMenus.register(helper::register));
        event.register(Registries.RECIPE_SERIALIZER, helper -> ModRecipes.register(helper::register));
        event.register(Registries.CREATIVE_MODE_TAB, helper -> ModCreativeTabs.register(helper::register));
    }
}
