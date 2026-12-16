package fr.perret.logimod.registry;

import fr.perret.logimod.LogiMod;
import fr.perret.logimod.material.MaterialTestBlockEntity;
import java.util.function.BiConsumer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntityType;

public final class ModBlockEntities {
    @SuppressWarnings("DataFlowIssue") // the data fixer type is optional
    public static final BlockEntityType<MaterialTestBlockEntity> MATERIAL_TEST_BLOCK = BlockEntityType.Builder.of(
                    MaterialTestBlockEntity::new, ModBlocks.MATERIAL_TEST_BLOCK)
            .build(null);

    private ModBlockEntities() {}

    public static void register(BiConsumer<ResourceLocation, BlockEntityType<?>> registry) {
        registry.accept(LogiMod.id("material_test_block"), MATERIAL_TEST_BLOCK);
    }
}
