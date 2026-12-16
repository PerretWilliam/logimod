package fr.perret.logimod.material;

import fr.perret.logimod.LogiMod;
import fr.perret.logimod.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;

public final class MaterialGameTests {
    private static final BlockPos POS = new BlockPos(1, 1, 1);

    @GameTest(template = LogiMod.MOD_ID + ":empty")
    public static void colorComesFromDataPack(GameTestHelper helper) {
        helper.setBlock(POS, ModBlocks.MATERIAL_TEST_BLOCK);
        MaterialTestBlockEntity blockEntity = helper.getBlockEntity(POS);

        blockEntity.setMaterial(ResourceKey.create(Material.REGISTRY, LogiMod.id("iron")));

        // Value from data/logimod/logimod/material/iron.json.
        helper.assertValueEqual(blockEntity.color(), 0xD8D8D8, "iron color");
        helper.succeed();
    }

    @GameTest(template = LogiMod.MOD_ID + ":empty")
    public static void unknownMaterialFallsBackToDefaultColor(GameTestHelper helper) {
        helper.setBlock(POS, ModBlocks.MATERIAL_TEST_BLOCK);
        MaterialTestBlockEntity blockEntity = helper.getBlockEntity(POS);

        blockEntity.setMaterial(ResourceKey.create(Material.REGISTRY, LogiMod.id("missing")));

        helper.assertValueEqual(blockEntity.color(), MaterialTestBlockEntity.DEFAULT_COLOR, "default color");
        helper.succeed();
    }
}
