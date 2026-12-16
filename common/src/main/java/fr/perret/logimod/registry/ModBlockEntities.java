package fr.perret.logimod.registry;

import fr.perret.logimod.LogiMod;
import fr.perret.logimod.chest.ChestBlockEntity;
import java.util.function.BiConsumer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntityType;

public final class ModBlockEntities {
    @SuppressWarnings("DataFlowIssue") // the data fixer type is optional
    public static final BlockEntityType<ChestBlockEntity> CHEST =
            BlockEntityType.Builder.of(ChestBlockEntity::new, ModBlocks.CHEST).build(null);

    private ModBlockEntities() {}

    public static void register(BiConsumer<ResourceLocation, BlockEntityType<?>> registry) {
        registry.accept(LogiMod.id("chest"), CHEST);
    }
}
