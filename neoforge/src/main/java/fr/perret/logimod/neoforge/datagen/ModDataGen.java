package fr.perret.logimod.neoforge.datagen;

import fr.perret.logimod.LogiMod;
import fr.perret.logimod.material.Material;
import fr.perret.logimod.registry.ModBlocks;
import fr.perret.logimod.registry.ModComponents;
import fr.perret.logimod.registry.ModItems;
import fr.perret.logimod.registry.ModTags;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.data.PackOutput;
import net.minecraft.data.loot.BlockLootSubProvider;
import net.minecraft.data.loot.LootTableProvider;
import net.minecraft.data.recipes.RecipeCategory;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.data.recipes.RecipeProvider;
import net.minecraft.data.recipes.ShapedRecipeBuilder;
import net.minecraft.data.tags.ItemTagsProvider;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.storage.loot.functions.CopyComponentsFunction;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.neoforged.neoforge.client.model.generators.BlockStateProvider;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.data.BlockTagsProvider;
import net.neoforged.neoforge.common.data.ExistingFileHelper;
import net.neoforged.neoforge.common.data.LanguageProvider;
import net.neoforged.neoforge.data.event.GatherDataEvent;

/** Generates every asset and data file except materials and Patchouli pages. Run with {@code :neoforge:runData}. */
public final class ModDataGen {
    /** Chest recipes: eight of the ingredient around a wooden chest, except netherite. */
    private static final Map<String, TagKey<Item>> CHEST_INGREDIENTS = Map.of(
            "leather", Tags.Items.LEATHERS,
            "copper", Tags.Items.INGOTS_COPPER,
            "iron", Tags.Items.INGOTS_IRON,
            "gold", Tags.Items.INGOTS_GOLD,
            "diamond", Tags.Items.GEMS_DIAMOND,
            "obsidian", Tags.Items.OBSIDIANS);

    private ModDataGen() {}

    public static void gather(GatherDataEvent event) {
        var generator = event.getGenerator();
        PackOutput output = generator.getPackOutput();
        ExistingFileHelper files = event.getExistingFileHelper();
        var lookup = event.getLookupProvider();

        generator.addProvider(event.includeClient(), new BlockStates(output, files));
        generator.addProvider(
                event.includeClient(),
                new Lang(
                        output,
                        "en_us",
                        Map.ofEntries(
                                Map.entry("itemGroup.logimod", "LogiMod"),
                                Map.entry("book.logimod.guide.name", "LogiMod Guide"),
                                Map.entry(
                                        "book.logimod.guide.landing",
                                        "Storage, pipes and automation, one material at a time."),
                                Map.entry("block.logimod.chest", "Chest"),
                                Map.entry("block.logimod.chest.material", "%s Chest"),
                                Map.entry("material.logimod.leather", "Leather"),
                                Map.entry("material.logimod.copper", "Copper"),
                                Map.entry("material.logimod.iron", "Iron"),
                                Map.entry("material.logimod.gold", "Gold"),
                                Map.entry("material.logimod.diamond", "Diamond"),
                                Map.entry("material.logimod.obsidian", "Obsidian"),
                                Map.entry("material.logimod.netherite", "Netherite"))));
        generator.addProvider(
                event.includeClient(),
                new Lang(
                        output,
                        "fr_fr",
                        Map.ofEntries(
                                Map.entry("itemGroup.logimod", "LogiMod"),
                                Map.entry("book.logimod.guide.name", "Guide LogiMod"),
                                Map.entry(
                                        "book.logimod.guide.landing",
                                        "Stockage, tuyaux et automatisation, un matériau à la fois."),
                                Map.entry("block.logimod.chest", "Coffre"),
                                Map.entry("block.logimod.chest.material", "Coffre en %s"),
                                Map.entry("material.logimod.leather", "cuir"),
                                Map.entry("material.logimod.copper", "cuivre"),
                                Map.entry("material.logimod.iron", "fer"),
                                Map.entry("material.logimod.gold", "or"),
                                Map.entry("material.logimod.diamond", "diamant"),
                                Map.entry("material.logimod.obsidian", "obsidienne"),
                                Map.entry("material.logimod.netherite", "netherite"))));
        generator.addProvider(
                event.includeServer(),
                new LootTableProvider(
                        output,
                        Set.of(),
                        List.of(new LootTableProvider.SubProviderEntry(BlockLoot::new, LootContextParamSets.BLOCK)),
                        lookup));
        generator.addProvider(event.includeServer(), new Recipes(output, lookup));
        var blockTags = generator.addProvider(event.includeServer(), new BlockTagProvider(output, lookup, files));
        generator.addProvider(
                event.includeServer(), new ItemTagProvider(output, lookup, blockTags.contentsGetter(), files));
    }

    private static ItemStack chest(String material) {
        ItemStack stack = new ItemStack(ModItems.CHEST);
        stack.set(ModComponents.MATERIAL, ResourceKey.create(Material.REGISTRY, LogiMod.id(material)));
        return stack;
    }

    private static final class BlockStates extends BlockStateProvider {
        BlockStates(PackOutput output, ExistingFileHelper files) {
            super(output, LogiMod.MOD_ID, files);
        }

        @Override
        protected void registerStatesAndModels() {
            // Drawn by ChestRenderer: the block model only provides the particle texture.
            var particle = modLoc("block/chest");
            simpleBlock(ModBlocks.CHEST, models().getBuilder("chest").texture("particle", particle));
            itemModels().withExistingParent("chest", mcLoc("item/chest")).texture("particle", particle);
        }
    }

    private static final class Lang extends LanguageProvider {
        private final Map<String, String> translations;

        Lang(PackOutput output, String locale, Map<String, String> translations) {
            super(output, LogiMod.MOD_ID, locale);
            this.translations = translations;
        }

        @Override
        protected void addTranslations() {
            translations.forEach(this::add);
        }
    }

    private static final class BlockLoot extends BlockLootSubProvider {
        BlockLoot(HolderLookup.Provider registries) {
            super(Set.of(), FeatureFlags.REGISTRY.allFlags(), registries);
        }

        @Override
        protected void generate() {
            add(
                    ModBlocks.CHEST,
                    block -> createSingleItemTable(block)
                            .apply(CopyComponentsFunction.copyComponents(CopyComponentsFunction.Source.BLOCK_ENTITY)
                                    .include(ModComponents.MATERIAL)
                                    .include(DataComponents.CUSTOM_NAME)));
        }

        @Override
        protected Iterable<Block> getKnownBlocks() {
            return List.of(ModBlocks.CHEST);
        }
    }

    private static final class Recipes extends RecipeProvider {
        Recipes(PackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
            super(output, registries);
        }

        @Override
        protected void buildRecipes(RecipeOutput output) {
            CHEST_INGREDIENTS.forEach(
                    (material, ingredient) -> ShapedRecipeBuilder.shaped(RecipeCategory.DECORATIONS, chest(material))
                            .pattern("###")
                            .pattern("#C#")
                            .pattern("###")
                            .define('#', ingredient)
                            .define('C', Tags.Items.CHESTS_WOODEN)
                            .unlockedBy("has_ingredient", has(ingredient))
                            .save(output, LogiMod.id("chest/" + material)));
            ShapedRecipeBuilder.shaped(RecipeCategory.DECORATIONS, chest("netherite"))
                    .pattern("DND")
                    .pattern("DCD")
                    .pattern("DDD")
                    .define('D', Tags.Items.GEMS_DIAMOND)
                    .define('N', Tags.Items.INGOTS_NETHERITE)
                    .define('C', Tags.Items.CHESTS_WOODEN)
                    .unlockedBy("has_netherite", has(Tags.Items.INGOTS_NETHERITE))
                    .save(output, LogiMod.id("chest/netherite"));
        }
    }

    private static final class BlockTagProvider extends BlockTagsProvider {
        BlockTagProvider(
                PackOutput output, CompletableFuture<HolderLookup.Provider> registries, ExistingFileHelper files) {
            super(output, registries, LogiMod.MOD_ID, files);
        }

        @Override
        protected void addTags(HolderLookup.Provider registries) {
            // Wooden and metal chests share one block: either tool mines it faster, none is required.
            tag(BlockTags.MINEABLE_WITH_AXE).add(ModBlocks.CHEST);
            tag(BlockTags.MINEABLE_WITH_PICKAXE).add(ModBlocks.CHEST);
        }
    }

    private static final class ItemTagProvider extends ItemTagsProvider {
        ItemTagProvider(
                PackOutput output,
                CompletableFuture<HolderLookup.Provider> registries,
                CompletableFuture<TagLookup<Block>> blockTags,
                ExistingFileHelper files) {
            super(output, registries, blockTags, LogiMod.MOD_ID, files);
        }

        @Override
        protected void addTags(HolderLookup.Provider registries) {
            // Empty until the first module item exists; the module slots already check it.
            tag(ModTags.MODULES);
        }
    }
}
