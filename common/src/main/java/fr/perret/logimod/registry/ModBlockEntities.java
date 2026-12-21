package fr.perret.logimod.registry;

import fr.perret.logimod.LogiMod;
import fr.perret.logimod.central.CentralBlockEntity;
import fr.perret.logimod.chest.ChestBlockEntity;
import fr.perret.logimod.crafting.CraftingTableBlockEntity;
import fr.perret.logimod.furnace.FurnaceBlockEntity;
import fr.perret.logimod.pipe.FluidPipeBlockEntity;
import fr.perret.logimod.pipe.ItemPipeBlockEntity;
import java.util.function.BiConsumer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntityType;

public final class ModBlockEntities {
    @SuppressWarnings("DataFlowIssue") // the data fixer type is optional
    public static final BlockEntityType<ChestBlockEntity> CHEST =
            BlockEntityType.Builder.of(ChestBlockEntity::new, ModBlocks.CHEST).build(null);

    @SuppressWarnings("DataFlowIssue")
    public static final BlockEntityType<ItemPipeBlockEntity> ITEM_PIPE = BlockEntityType.Builder.of(
                    ItemPipeBlockEntity::new, ModBlocks.ITEM_PIPE, ModBlocks.ITEM_PIPE_BRIDGE)
            .build(null);

    @SuppressWarnings("DataFlowIssue")
    public static final BlockEntityType<FurnaceBlockEntity> FURNACE = BlockEntityType.Builder.of(
                    FurnaceBlockEntity::new, ModBlocks.FURNACE)
            .build(null);

    @SuppressWarnings("DataFlowIssue")
    public static final BlockEntityType<FluidPipeBlockEntity> FLUID_PIPE = BlockEntityType.Builder.of(
                    FluidPipeBlockEntity::new, ModBlocks.FLUID_PIPE)
            .build(null);

    @SuppressWarnings("DataFlowIssue")
    public static final BlockEntityType<CentralBlockEntity> CENTRAL = BlockEntityType.Builder.of(
                    CentralBlockEntity::new, ModBlocks.CENTRAL)
            .build(null);

    @SuppressWarnings("DataFlowIssue")
    public static final BlockEntityType<CraftingTableBlockEntity> CRAFTING_TABLE = BlockEntityType.Builder.of(
                    CraftingTableBlockEntity::new, ModBlocks.CRAFTING_TABLE)
            .build(null);

    private ModBlockEntities() {}

    public static void register(BiConsumer<ResourceLocation, BlockEntityType<?>> registry) {
        registry.accept(LogiMod.id("chest"), CHEST);
        registry.accept(LogiMod.id("item_pipe"), ITEM_PIPE);
        registry.accept(LogiMod.id("fluid_pipe"), FLUID_PIPE);
        registry.accept(LogiMod.id("furnace"), FURNACE);
        registry.accept(LogiMod.id("central"), CENTRAL);
        registry.accept(LogiMod.id("crafting_table"), CRAFTING_TABLE);
    }
}
