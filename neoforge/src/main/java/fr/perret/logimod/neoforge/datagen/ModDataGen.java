package fr.perret.logimod.neoforge.datagen;

import fr.perret.logimod.LogiMod;
import fr.perret.logimod.registry.ModBlocks;
import fr.perret.logimod.registry.ModComponents;
import java.util.List;
import java.util.Set;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.data.loot.BlockLootSubProvider;
import net.minecraft.data.loot.LootTableProvider;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.storage.loot.functions.CopyComponentsFunction;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.neoforged.neoforge.client.model.generators.BlockStateProvider;
import net.neoforged.neoforge.common.data.ExistingFileHelper;
import net.neoforged.neoforge.common.data.LanguageProvider;
import net.neoforged.neoforge.data.event.GatherDataEvent;

/** Generates every asset and data file except materials and Patchouli pages. Run with {@code :neoforge:runData}. */
public final class ModDataGen {
    private ModDataGen() {}

    public static void gather(GatherDataEvent event) {
        var generator = event.getGenerator();
        PackOutput output = generator.getPackOutput();
        ExistingFileHelper files = event.getExistingFileHelper();

        generator.addProvider(event.includeClient(), new BlockStates(output, files));
        generator.addProvider(event.includeClient(), new Lang(output, "en_us", "LogiMod", "Material Test Block"));
        generator.addProvider(event.includeClient(), new Lang(output, "fr_fr", "LogiMod", "Bloc de test de matériau"));
        generator.addProvider(
                event.includeServer(),
                new LootTableProvider(
                        output,
                        Set.of(),
                        List.of(new LootTableProvider.SubProviderEntry(BlockLoot::new, LootContextParamSets.BLOCK)),
                        event.getLookupProvider()));
    }

    private static final class BlockStates extends BlockStateProvider {
        BlockStates(PackOutput output, ExistingFileHelper files) {
            super(output, LogiMod.MOD_ID, files);
        }

        @Override
        protected void registerStatesAndModels() {
            // The leaves parent is a cube_all with tintindex 0 on every face.
            var model = models().withExistingParent("material_test_block", mcLoc("block/leaves"))
                    .texture("all", modLoc("block/material_test_block"));
            simpleBlockWithItem(ModBlocks.MATERIAL_TEST_BLOCK, model);
        }
    }

    private static final class Lang extends LanguageProvider {
        private final String tabName;
        private final String testBlockName;

        Lang(PackOutput output, String locale, String tabName, String testBlockName) {
            super(output, LogiMod.MOD_ID, locale);
            this.tabName = tabName;
            this.testBlockName = testBlockName;
        }

        @Override
        protected void addTranslations() {
            add("itemGroup.logimod", tabName);
            add(ModBlocks.MATERIAL_TEST_BLOCK, testBlockName);
        }
    }

    private static final class BlockLoot extends BlockLootSubProvider {
        BlockLoot(HolderLookup.Provider registries) {
            super(Set.of(), FeatureFlags.REGISTRY.allFlags(), registries);
        }

        @Override
        protected void generate() {
            add(
                    ModBlocks.MATERIAL_TEST_BLOCK,
                    block -> createSingleItemTable(block)
                            .apply(CopyComponentsFunction.copyComponents(CopyComponentsFunction.Source.BLOCK_ENTITY)
                                    .include(ModComponents.MATERIAL)));
        }

        @Override
        protected Iterable<Block> getKnownBlocks() {
            return List.of(ModBlocks.MATERIAL_TEST_BLOCK);
        }
    }
}
