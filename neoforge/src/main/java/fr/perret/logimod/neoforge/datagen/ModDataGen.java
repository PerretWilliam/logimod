package fr.perret.logimod.neoforge.datagen;

import fr.perret.logimod.LogiMod;
import fr.perret.logimod.material.Material;
import fr.perret.logimod.material.TierRecipe;
import fr.perret.logimod.pipe.FluidPipeBlock;
import fr.perret.logimod.pipe.ItemPipeBlock;
import fr.perret.logimod.pipe.PipeBlock;
import fr.perret.logimod.pipe.PipeConnection;
import fr.perret.logimod.registry.ModBlocks;
import fr.perret.logimod.registry.ModComponents;
import fr.perret.logimod.registry.ModItems;
import fr.perret.logimod.registry.ModTags;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.PackOutput;
import net.minecraft.data.loot.BlockLootSubProvider;
import net.minecraft.data.loot.LootTableProvider;
import net.minecraft.data.recipes.RecipeCategory;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.data.recipes.RecipeProvider;
import net.minecraft.data.recipes.ShapedRecipeBuilder;
import net.minecraft.data.tags.ItemTagsProvider;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.storage.loot.functions.CopyComponentsFunction;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.neoforged.neoforge.client.model.generators.BlockStateProvider;
import net.neoforged.neoforge.client.model.generators.ModelBuilder;
import net.neoforged.neoforge.client.model.generators.ModelFile;
import net.neoforged.neoforge.client.model.generators.MultiPartBlockStateBuilder;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.common.data.BlockTagsProvider;
import net.neoforged.neoforge.common.data.ExistingFileHelper;
import net.neoforged.neoforge.common.data.LanguageProvider;
import net.neoforged.neoforge.data.event.GatherDataEvent;

/** Generates every asset and data file except materials and Patchouli pages. Run with {@code :neoforge:runData}. */
public final class ModDataGen {
    /** Chest recipes: eight of the ingredient around the previous tier (leather: a wooden chest), except netherite. */
    private static final Map<String, TagKey<Item>> CHEST_INGREDIENTS = Map.of(
            "leather", Tags.Items.LEATHERS,
            "copper", Tags.Items.INGOTS_COPPER,
            "iron", Tags.Items.INGOTS_IRON,
            "gold", Tags.Items.INGOTS_GOLD,
            "diamond", Tags.Items.GEMS_DIAMOND,
            "obsidian", Tags.Items.OBSIDIANS);

    /** Furnace recipes: eight of the ingredient around the previous tier (copper: a furnace), except netherite. */
    private static final Map<String, TagKey<Item>> FURNACE_INGREDIENTS = Map.of(
            "copper", Tags.Items.INGOTS_COPPER,
            "iron", Tags.Items.INGOTS_IRON,
            "gold", Tags.Items.INGOTS_GOLD,
            "diamond", Tags.Items.GEMS_DIAMOND,
            "obsidian", Tags.Items.OBSIDIANS);

    /** Pipe recipes: six of the ingredient around the previous tier (copper: glass), except netherite. Same for modules. */
    private static final Map<String, TagKey<Item>> PIPE_INGREDIENTS = Map.of(
            "copper", Tags.Items.INGOTS_COPPER,
            "iron", Tags.Items.INGOTS_IRON,
            "gold", Tags.Items.INGOTS_GOLD,
            "diamond", Tags.Items.GEMS_DIAMOND);

    /** Previous tiers. Leather only exists for chests, obsidian for chests and furnaces. */
    private static final Map<String, List<String>> PREVIOUS = Map.of(
            "copper", List.of("leather"),
            "iron", List.of("copper"),
            "gold", List.of("iron"),
            "diamond", List.of("gold"),
            "obsidian", List.of("diamond"),
            "netherite", List.of("diamond", "obsidian"));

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
                                Map.entry("block.logimod.item_pipe", "Item Pipe"),
                                Map.entry("block.logimod.item_pipe.material", "%s Item Pipe"),
                                Map.entry("block.logimod.item_pipe_bridge", "Item Pipe Bridge"),
                                Map.entry("block.logimod.item_pipe_bridge.material", "%s Item Pipe Bridge"),
                                Map.entry("block.logimod.furnace", "Furnace"),
                                Map.entry("block.logimod.furnace.material", "%s Furnace"),
                                Map.entry("item.logimod.speed_module", "Speed Module"),
                                Map.entry("item.logimod.speed_module.material", "%s Speed Module"),
                                Map.entry("item.logimod.efficiency_module", "Efficiency Module"),
                                Map.entry("item.logimod.efficiency_module.material", "%s Efficiency Module"),
                                Map.entry("item.logimod.duplication_module", "Duplication Module"),
                                Map.entry("item.logimod.duplication_module.material", "%s Duplication Module"),
                                Map.entry("tooltip.logimod.furnace.speed", "Speed: %s"),
                                Map.entry("tooltip.logimod.furnace.fuel", "Items per fuel: %s"),
                                Map.entry("tooltip.logimod.furnace.duplication", "Chance to double ores: %s"),
                                Map.entry("item.logimod.sorting_module", "Sorting Module"),
                                Map.entry(
                                        "item.logimod.sorting_module.description", "Sorts the chest when it is opened"),
                                Map.entry("item.logimod.filter_module", "Filter Module"),
                                Map.entry(
                                        "item.logimod.filter_module.description",
                                        "Pipes and hoppers only put these items into the chest"),
                                Map.entry("item.logimod.compacting_module", "Compacting Module"),
                                Map.entry(
                                        "item.logimod.compacting_module.description",
                                        "Crafts items into blocks that can be crafted back"),
                                Map.entry(
                                        "tooltip.logimod.filter.edit",
                                        "Right-click with an item: add or remove. Sneak + right-click: clear"),
                                Map.entry("tooltip.logimod.slots", "Slots: %s"),
                                Map.entry("tooltip.logimod.module_slots", "Module slots: %s"),
                                Map.entry("tooltip.logimod.blast_resistance", "Blast resistance: %s"),
                                Map.entry("block.logimod.fluid_pipe", "Fluid Pipe"),
                                Map.entry("block.logimod.fluid_pipe.material", "%s Fluid Pipe"),
                                Map.entry("item.logimod.lava_module", "Lava Tank Module"),
                                Map.entry("item.logimod.lava_module.material", "%s Lava Tank Module"),
                                Map.entry("tooltip.logimod.furnace.lava_capacity", "Lava tank: %s mB"),
                                Map.entry("tooltip.logimod.furnace.lava", "Lava: %s / %s mB"),
                                Map.entry("message.logimod.fluid_pipe.input", "Input: takes fluid from the tank"),
                                Map.entry("message.logimod.fluid_pipe.output", "Output: fills the tank"),
                                Map.entry("message.logimod.fluid_pipe.spill", "Open: pours fluid into the world"),
                                Map.entry("item.logimod.wrench", "Wrench"),
                                Map.entry("item.logimod.linking_tool", "Linking Tool"),
                                Map.entry("block.logimod.central", "Terminal"),
                                Map.entry("block.logimod.central.material", "%s Terminal"),
                                Map.entry("item.logimod.furnace_monitor_module", "Furnace Monitor Module"),
                                Map.entry(
                                        "item.logimod.furnace_monitor_module.description",
                                        "For a terminal: shows what the connected furnaces are cooking"),
                                Map.entry("tooltip.logimod.central.inventories", "Inventories reached: %s"),
                                Map.entry("tooltip.logimod.central.count", "Quantity: %s"),
                                Map.entry("tooltip.logimod.central.position", "At %s, %s, %s"),
                                Map.entry(
                                        "tooltip.logimod.central.full", "Limit reached: other inventories are ignored"),
                                Map.entry("tooltip.logimod.central.progress", "Progress: %s%%"),
                                Map.entry("tooltip.logimod.central.burn", "Fuel left: %s%%"),
                                Map.entry("screen.logimod.central.search", "Search, @mod"),
                                Map.entry("screen.logimod.central.network", "Network: %s/%s"),
                                Map.entry("screen.logimod.central.all", "Everything"),
                                Map.entry("screen.logimod.central.empty", "No inventory connected"),
                                Map.entry("screen.logimod.central.no_furnace", "No furnace connected"),
                                Map.entry("screen.logimod.central.furnaces", "Show the furnaces"),
                                Map.entry("screen.logimod.central.items", "Show the items"),
                                Map.entry("screen.logimod.central.sort.count", "Sorted by quantity"),
                                Map.entry("screen.logimod.central.sort.name", "Sorted by name"),
                                Map.entry("screen.logimod.central.sort.mod", "Sorted by mod"),
                                Map.entry("block.logimod.crafting_table", "Automatic Crafting Table"),
                                Map.entry("block.logimod.crafting_table.material", "%s Automatic Crafting Table"),
                                Map.entry("item.logimod.recipe_module", "Recipe Module"),
                                Map.entry("item.logimod.recipe_module.assigned", "Recipe Module: %s"),
                                Map.entry(
                                        "item.logimod.recipe_module.description",
                                        "For an automatic crafting table. Right-click in hand: choose the recipe"),
                                Map.entry("item.logimod.auto_craft_module", "Auto-Craft Module"),
                                Map.entry(
                                        "item.logimod.auto_craft_module.description",
                                        "For a terminal: orders crafts from the connected crafting tables"),
                                Map.entry("tooltip.logimod.recipe.line", "%s × %s"),
                                Map.entry("tooltip.logimod.recipe.invalid", "This grid crafts nothing"),
                                Map.entry("tooltip.logimod.crafting_table.recipes", "Recipe modules: %s"),
                                Map.entry("tooltip.logimod.crafting_table.cooldown", "Ticks per craft: %s"),
                                Map.entry("tooltip.logimod.central.ordered", "Crafts left: %s"),
                                Map.entry("tooltip.logimod.central.order", "Click: craft one. Shift + click: a stack"),
                                Map.entry("tooltip.logimod.central.cancel", "Right-click: cancel"),
                                Map.entry("screen.logimod.central.crafts", "Show the crafts"),
                                Map.entry("screen.logimod.central.no_craft", "No recipe connected"),
                                Map.entry("screen.logimod.crafting_table.ingredients", "Ingredients"),
                                Map.entry("screen.logimod.crafting_table.results", "Results"),
                                Map.entry("item.logimod.chest_upgrade", "Chest Upgrade"),
                                Map.entry("item.logimod.chest_upgrade.material", "%s Chest Upgrade"),
                                Map.entry("item.logimod.chest_upgrade.from", "Upgrades: %s"),
                                Map.entry(
                                        "item.logimod.chest_upgrade.description",
                                        "Sneak + right-click a placed chest. Double chest: 2 upgrades"),
                                Map.entry("message.logimod.chest_upgrade.upgraded", "Chest upgraded: %s"),
                                Map.entry("message.logimod.chest_upgrade.wrong_tier", "This upgrade only works on: %s"),
                                Map.entry(
                                        "message.logimod.chest_upgrade.not_enough",
                                        "%s upgrades are needed, one per chest"),
                                Map.entry("message.logimod.chest_upgrade.locked", "This chest is locked"),
                                Map.entry(
                                        "item.logimod.linking_tool.description",
                                        "Right-click two chests: they share their contents. Used up by the link"),
                                Map.entry("tooltip.logimod.link_start", "First chest: %s (%s)"),
                                Map.entry(
                                        "message.logimod.linking_tool.start",
                                        "First chest chosen: now use the tool on the second one"),
                                Map.entry("message.logimod.linking_tool.cancelled", "Choice cancelled"),
                                Map.entry("message.logimod.linking_tool.linked", "Chests linked"),
                                Map.entry(
                                        "message.logimod.linking_tool.already_linked", "This chest is already linked"),
                                Map.entry(
                                        "message.logimod.linking_tool.missing",
                                        "The first chest is gone or already linked: start again"),
                                Map.entry(
                                        "message.logimod.linking_tool.different",
                                        "Both chests must have the same material and size"),
                                Map.entry(
                                        "message.logimod.linking_tool.not_empty",
                                        "One of the two chests must be empty, modules included"),
                                Map.entry("message.logimod.linking_tool.locked", "This chest is locked"),
                                Map.entry("message.logimod.pipe.none", "Disabled"),
                                Map.entry("message.logimod.pipe.pipe", "Connected"),
                                Map.entry("message.logimod.pipe.input", "Input: takes items from the inventory"),
                                Map.entry("message.logimod.pipe.output", "Output: puts items into the inventory"),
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
                                Map.entry("block.logimod.item_pipe", "Tuyau d'items"),
                                Map.entry("block.logimod.item_pipe.material", "Tuyau d'items en %s"),
                                Map.entry("block.logimod.item_pipe_bridge", "Pont de tuyaux d'items"),
                                Map.entry("block.logimod.item_pipe_bridge.material", "Pont de tuyaux d'items en %s"),
                                Map.entry("block.logimod.furnace", "Four"),
                                Map.entry("block.logimod.furnace.material", "Four en %s"),
                                Map.entry("item.logimod.speed_module", "Module de vitesse"),
                                Map.entry("item.logimod.speed_module.material", "Module de vitesse en %s"),
                                Map.entry("item.logimod.efficiency_module", "Module de rendement"),
                                Map.entry("item.logimod.efficiency_module.material", "Module de rendement en %s"),
                                Map.entry("item.logimod.duplication_module", "Module de duplication"),
                                Map.entry("item.logimod.duplication_module.material", "Module de duplication en %s"),
                                Map.entry("tooltip.logimod.furnace.speed", "Vitesse : %s"),
                                Map.entry("tooltip.logimod.furnace.fuel", "Items par combustible : %s"),
                                Map.entry("tooltip.logimod.furnace.duplication", "Chance de doubler les minerais : %s"),
                                Map.entry("item.logimod.sorting_module", "Module de tri"),
                                Map.entry("item.logimod.sorting_module.description", "Trie le coffre à son ouverture"),
                                Map.entry("item.logimod.filter_module", "Module de filtre"),
                                Map.entry(
                                        "item.logimod.filter_module.description",
                                        "Tuyaux et entonnoirs ne déposent que ces items dans le coffre"),
                                Map.entry("item.logimod.compacting_module", "Module de compaction"),
                                Map.entry(
                                        "item.logimod.compacting_module.description",
                                        "Transforme les items en blocs, si l'opération est réversible"),
                                Map.entry(
                                        "tooltip.logimod.filter.edit",
                                        "Clic droit avec un item : ajouter ou retirer. Accroupi + clic droit : vider"),
                                Map.entry("tooltip.logimod.slots", "Emplacements : %s"),
                                Map.entry("tooltip.logimod.module_slots", "Emplacements de modules : %s"),
                                Map.entry("tooltip.logimod.blast_resistance", "Résistance aux explosions : %s"),
                                Map.entry("block.logimod.fluid_pipe", "Tuyau de fluides"),
                                Map.entry("block.logimod.fluid_pipe.material", "Tuyau de fluides en %s"),
                                Map.entry("item.logimod.lava_module", "Module réservoir à lave"),
                                Map.entry("item.logimod.lava_module.material", "Module réservoir à lave en %s"),
                                Map.entry("tooltip.logimod.furnace.lava_capacity", "Réservoir à lave : %s mB"),
                                Map.entry("tooltip.logimod.furnace.lava", "Lave : %s / %s mB"),
                                Map.entry("message.logimod.fluid_pipe.input", "Entrée : prend le fluide du réservoir"),
                                Map.entry("message.logimod.fluid_pipe.output", "Sortie : remplit le réservoir"),
                                Map.entry(
                                        "message.logimod.fluid_pipe.spill", "Ouvert : déverse le fluide dans le monde"),
                                Map.entry("item.logimod.wrench", "Clé de réglage"),
                                Map.entry("item.logimod.linking_tool", "Outil de liaison"),
                                Map.entry("block.logimod.central", "Centrale"),
                                Map.entry("block.logimod.central.material", "Centrale en %s"),
                                Map.entry("item.logimod.furnace_monitor_module", "Module de suivi des fours"),
                                Map.entry(
                                        "item.logimod.furnace_monitor_module.description",
                                        "Pour une centrale : montre les cuissons des fours connectés"),
                                Map.entry("tooltip.logimod.central.inventories", "Inventaires accessibles : %s"),
                                Map.entry("tooltip.logimod.central.count", "Quantité : %s"),
                                Map.entry("tooltip.logimod.central.position", "En %s, %s, %s"),
                                Map.entry(
                                        "tooltip.logimod.central.full",
                                        "Limite atteinte : d'autres inventaires sont ignorés"),
                                Map.entry("tooltip.logimod.central.progress", "Cuisson : %s %%"),
                                Map.entry("tooltip.logimod.central.burn", "Combustible restant : %s %%"),
                                Map.entry("screen.logimod.central.search", "Rechercher, @mod"),
                                Map.entry("screen.logimod.central.network", "Réseau : %s/%s"),
                                Map.entry("screen.logimod.central.all", "Tout"),
                                Map.entry("screen.logimod.central.empty", "Aucun inventaire connecté"),
                                Map.entry("screen.logimod.central.no_furnace", "Aucun four connecté"),
                                Map.entry("screen.logimod.central.furnaces", "Voir les fours"),
                                Map.entry("screen.logimod.central.items", "Voir les items"),
                                Map.entry("screen.logimod.central.sort.count", "Trié par quantité"),
                                Map.entry("screen.logimod.central.sort.name", "Trié par nom"),
                                Map.entry("screen.logimod.central.sort.mod", "Trié par mod"),
                                Map.entry("block.logimod.crafting_table", "Table de craft automatique"),
                                Map.entry("block.logimod.crafting_table.material", "Table de craft automatique en %s"),
                                Map.entry("item.logimod.recipe_module", "Module de recette"),
                                Map.entry("item.logimod.recipe_module.assigned", "Module de recette : %s"),
                                Map.entry(
                                        "item.logimod.recipe_module.description",
                                        "Pour une table de craft automatique. Clic droit en main : choisir la recette"),
                                Map.entry("item.logimod.auto_craft_module", "Module d'auto-craft"),
                                Map.entry(
                                        "item.logimod.auto_craft_module.description",
                                        "Pour une centrale : commande des crafts aux tables connectées"),
                                Map.entry("tooltip.logimod.recipe.line", "%s × %s"),
                                Map.entry("tooltip.logimod.recipe.invalid", "Cette grille ne donne rien"),
                                Map.entry("tooltip.logimod.crafting_table.recipes", "Modules de recette : %s"),
                                Map.entry("tooltip.logimod.crafting_table.cooldown", "Ticks par craft : %s"),
                                Map.entry("tooltip.logimod.central.ordered", "Crafts restants : %s"),
                                Map.entry(
                                        "tooltip.logimod.central.order",
                                        "Clic : un craft. Majuscule + clic : une pile"),
                                Map.entry("tooltip.logimod.central.cancel", "Clic droit : annuler"),
                                Map.entry("screen.logimod.central.crafts", "Voir les crafts"),
                                Map.entry("screen.logimod.central.no_craft", "Aucune recette connectée"),
                                Map.entry("screen.logimod.crafting_table.ingredients", "Ingrédients"),
                                Map.entry("screen.logimod.crafting_table.results", "Résultats"),
                                Map.entry("item.logimod.chest_upgrade", "Amélioration de coffre"),
                                Map.entry("item.logimod.chest_upgrade.material", "Amélioration de coffre en %s"),
                                Map.entry("item.logimod.chest_upgrade.from", "Améliore : %s"),
                                Map.entry(
                                        "item.logimod.chest_upgrade.description",
                                        "Accroupi + clic droit sur un coffre posé. Coffre double : 2 améliorations"),
                                Map.entry("message.logimod.chest_upgrade.upgraded", "Coffre amélioré : %s"),
                                Map.entry(
                                        "message.logimod.chest_upgrade.wrong_tier",
                                        "Cette amélioration ne marche que sur : %s"),
                                Map.entry(
                                        "message.logimod.chest_upgrade.not_enough",
                                        "Il faut %s améliorations, une par coffre"),
                                Map.entry("message.logimod.chest_upgrade.locked", "Ce coffre est verrouillé"),
                                Map.entry(
                                        "item.logimod.linking_tool.description",
                                        "Clic droit sur deux coffres : ils partagent leur contenu. Consommé par la liaison"),
                                Map.entry("tooltip.logimod.link_start", "Premier coffre : %s (%s)"),
                                Map.entry(
                                        "message.logimod.linking_tool.start",
                                        "Premier coffre choisi : utilise l'outil sur le second"),
                                Map.entry("message.logimod.linking_tool.cancelled", "Choix annulé"),
                                Map.entry("message.logimod.linking_tool.linked", "Coffres liés"),
                                Map.entry("message.logimod.linking_tool.already_linked", "Ce coffre est déjà lié"),
                                Map.entry(
                                        "message.logimod.linking_tool.missing",
                                        "Le premier coffre a disparu ou est déjà lié : recommence"),
                                Map.entry(
                                        "message.logimod.linking_tool.different",
                                        "Les deux coffres doivent avoir le même matériau et la même taille"),
                                Map.entry(
                                        "message.logimod.linking_tool.not_empty",
                                        "L'un des deux coffres doit être vide, modules compris"),
                                Map.entry("message.logimod.linking_tool.locked", "Ce coffre est verrouillé"),
                                Map.entry("message.logimod.pipe.none", "Désactivé"),
                                Map.entry("message.logimod.pipe.pipe", "Connecté"),
                                Map.entry("message.logimod.pipe.input", "Entrée : prend les items de l'inventaire"),
                                Map.entry("message.logimod.pipe.output", "Sortie : dépose les items dans l'inventaire"),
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

    private static ItemStack of(Item item, int count, String material) {
        ItemStack stack = new ItemStack(item, count);
        stack.set(ModComponents.MATERIAL, ResourceKey.create(Material.REGISTRY, LogiMod.id(material)));
        return stack;
    }

    private static final class BlockStates extends BlockStateProvider {
        /** Shared by every pipe: building a model again would add its box again. */
        private final Map<String, ModelFile> collars = new HashMap<>();

        BlockStates(PackOutput output, ExistingFileHelper files) {
            super(output, LogiMod.MOD_ID, files);
        }

        @Override
        protected void registerStatesAndModels() {
            // Drawn by ChestRenderer: the block model only provides the particle texture.
            var particle = modLoc("block/chest");
            simpleBlock(ModBlocks.CHEST, models().getBuilder("chest").texture("particle", particle));
            itemModels().withExistingParent("chest", mcLoc("item/chest")).texture("particle", particle);

            pipe(ModBlocks.ITEM_PIPE, "item_pipe", 5);
            pipe(ModBlocks.ITEM_PIPE_BRIDGE, "item_pipe_bridge", 4);
            fluidPipe();
            itemModels().basicItem(ModItems.WRENCH);
            itemModels().basicItem(ModItems.LINKING_TOOL);

            // Drawn by FurnaceRenderer, with the particles of the vanilla furnace.
            var furnaceParticle = mcLoc("block/furnace_side");
            simpleBlock(ModBlocks.FURNACE, models().getBuilder("furnace").texture("particle", furnaceParticle));
            itemModels().withExistingParent("furnace", mcLoc("item/chest")).texture("particle", furnaceParticle);
            // Furnace modules: a frame in the color of the material. Chest modules have no tier: a wooden frame.
            for (String module : List.of("speed_module", "efficiency_module", "duplication_module", "lava_module")) {
                module(module, "module");
            }
            module("chest_upgrade", "module");
            central();
            craftingTable();
            for (String module : List.of(
                    "sorting_module",
                    "filter_module",
                    "compacting_module",
                    "furnace_monitor_module",
                    "auto_craft_module",
                    "recipe_module")) {
                module(module, "chest_module");
            }
        }

        /** A tinted cube, with a screen over its front. */
        private void central() {
            var model = models().withExistingParent("central", mcLoc("block/block"))
                    .renderType("cutout")
                    .texture("particle", modLoc("block/central"))
                    .texture("side", modLoc("block/central"))
                    .texture("screen", modLoc("block/central_screen"))
                    .element()
                    .allFaces((face, builder) ->
                            builder.texture("#side").cullface(face).tintindex(0))
                    .end()
                    .element()
                    .face(Direction.NORTH)
                    .texture("#screen")
                    .cullface(Direction.NORTH)
                    .end()
                    .end();
            horizontalBlock(ModBlocks.CENTRAL, model);
            simpleBlockItem(ModBlocks.CENTRAL, model);
        }

        /** The same tinted cube as the terminal, with a grid on top and a hatch on each side. */
        private void craftingTable() {
            var model = models().withExistingParent("crafting_table", mcLoc("block/block"))
                    .renderType("cutout")
                    .texture("particle", modLoc("block/central"))
                    .texture("casing", modLoc("block/central"))
                    .texture("top", modLoc("block/crafting_table_top"))
                    .texture("side", modLoc("block/crafting_table_side"))
                    .element()
                    .allFaces((face, builder) ->
                            builder.texture("#casing").cullface(face).tintindex(0))
                    .end()
                    .element()
                    .allFacesExcept(
                            (face, builder) -> builder.texture(face == Direction.UP ? "#top" : "#side")
                                    .cullface(face),
                            Set.of(Direction.DOWN))
                    .end();
            simpleBlockWithItem(ModBlocks.CRAFTING_TABLE, model);
        }

        private void module(String name, String frame) {
            itemModels()
                    .withExistingParent(name, mcLoc("item/generated"))
                    .texture("layer0", modLoc("item/" + frame))
                    .texture("layer1", modLoc("item/" + name));
        }

        /** Glass in a frame of the material, around the fluid drawn by FluidPipeRenderer; obsidian when clogged. */
        private void fluidPipe() {
            var block = ModBlocks.FLUID_PIPE;
            var glass = modLoc("block/fluid_pipe");
            var core = models().getBuilder("block/fluid_pipe_core")
                    .renderType("cutout")
                    .texture("particle", glass)
                    .texture("glass", glass);
            box(core, "#glass", 4, 4, 4, 12, 12, 12, true);
            var clogged = models().getBuilder("block/fluid_pipe_clogged")
                    .texture("particle", mcLoc("block/obsidian"))
                    .texture("core", mcLoc("block/obsidian"));
            box(clogged, "#core", 4, 4, 4, 12, 12, 12, false);
            var arm = models().getBuilder("block/fluid_pipe_arm")
                    .renderType("cutout")
                    .texture("particle", glass)
                    .texture("glass", glass);
            tube(arm, 0, 4);

            var parts = getMultipartBuilder(block);
            parts.part().modelFile(core).addModel().condition(FluidPipeBlock.CLOGGED, false);
            parts.part().modelFile(clogged).addModel().condition(FluidPipeBlock.CLOGGED, true);
            connections(parts, block, arm);

            var item = itemModels()
                    .withExistingParent("fluid_pipe", mcLoc("block/block"))
                    .renderType("cutout")
                    .texture("glass", glass);
            box(item, "#glass", 4, 4, 4, 12, 12, 12, true);
            tube(item, 0, 4);
            tube(item, 12, 16);
        }

        /** An arm without its ends, so that the fluid reads as one stream from pipe to pipe. */
        private static void tube(ModelBuilder<?> model, int z1, int z2) {
            var element = model.element().from(5, 5, z1).to(11, 11, z2);
            for (Direction face : List.of(Direction.UP, Direction.DOWN, Direction.WEST, Direction.EAST)) {
                element.face(face).texture("#glass").tintindex(0).end();
            }
            element.end();
        }

        /** A core, one arm per connected face and a colored collar against inventories. */
        private void pipe(ItemPipeBlock block, String name, int coreMin) {
            var core = models().getBuilder("block/" + name + "_core")
                    .texture("particle", modLoc("block/" + name))
                    .texture("core", modLoc("block/" + name));
            box(core, "#core", coreMin, coreMin, coreMin, 16 - coreMin, 16 - coreMin, 16 - coreMin, true);
            var arm = models().getBuilder("block/" + name + "_arm")
                    .texture("particle", modLoc("block/item_pipe"))
                    .texture("arm", modLoc("block/item_pipe"));
            box(arm, "#arm", 5, 5, 0, 11, 11, coreMin, true);

            var parts =
                    getMultipartBuilder(block).part().modelFile(core).addModel().end();
            connections(parts, block, arm);

            // In the inventory: a straight pipe, or a crossing for the bridge.
            var item = itemModels()
                    .withExistingParent(name, mcLoc("block/block"))
                    .texture("core", modLoc("block/" + name))
                    .texture("arm", modLoc("block/item_pipe"));
            box(item, "#core", coreMin, coreMin, coreMin, 16 - coreMin, 16 - coreMin, 16 - coreMin, true);
            box(item, "#arm", 5, 5, 0, 11, 11, coreMin, true);
            box(item, "#arm", 5, 5, 16 - coreMin, 11, 11, 16, true);
            if (block.isBridge()) {
                box(item, "#arm", 0, 5, 5, coreMin, 11, 11, true);
                box(item, "#arm", 16 - coreMin, 5, 5, 16, 11, 11, true);
            }
        }

        private void connections(MultiPartBlockStateBuilder parts, PipeBlock block, ModelFile arm) {
            for (Direction face : Direction.values()) {
                var property = block.connection(face);
                part(parts, arm, face)
                        .condition(
                                property,
                                property.getPossibleValues().stream()
                                        .filter(connection -> connection != PipeConnection.NONE)
                                        .toArray(PipeConnection[]::new));
                if (!block.isBridge()) {
                    part(parts, collar("input", 3), face).condition(property, PipeConnection.INPUT);
                    part(parts, collar("output", 4), face).condition(property, PipeConnection.OUTPUT);
                }
            }
        }

        /** The input collar is wider than the output one, so that they differ by more than their color. */
        private ModelFile collar(String name, int min) {
            return collars.computeIfAbsent(name, key -> newCollar(key, min));
        }

        private ModelFile newCollar(String name, int min) {
            var texture = modLoc("block/item_pipe_" + name);
            var collar = models().getBuilder("block/item_pipe_" + name)
                    .texture("particle", texture)
                    .texture("collar", texture);
            box(collar, "#collar", min, min, 0, 16 - min, 16 - min, 2, false);
            return collar;
        }

        private static void box(
                ModelBuilder<?> model,
                String texture,
                float x1,
                float y1,
                float z1,
                float x2,
                float y2,
                float z2,
                boolean tinted) {
            model.element()
                    .from(x1, y1, z1)
                    .to(x2, y2, z2)
                    .allFaces((face, builder) -> builder.texture(texture).tintindex(tinted ? 0 : -1))
                    .end();
        }

        /** Parts are modeled towards the north. */
        private static MultiPartBlockStateBuilder.PartBuilder part(
                MultiPartBlockStateBuilder parts, ModelFile model, Direction face) {
            int x = face == Direction.UP ? 270 : face == Direction.DOWN ? 90 : 0;
            int y = face.getAxis().isVertical() ? 0 : ((int) face.toYRot() + 180) % 360;
            return parts.part().modelFile(model).rotationX(x).rotationY(y).addModel();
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
            getKnownBlocks()
                    .forEach(known -> add(
                            known,
                            block -> createSingleItemTable(block)
                                    .apply(CopyComponentsFunction.copyComponents(
                                                    CopyComponentsFunction.Source.BLOCK_ENTITY)
                                            .include(ModComponents.MATERIAL)
                                            .include(DataComponents.CUSTOM_NAME))));
        }

        @Override
        protected Iterable<Block> getKnownBlocks() {
            return List.of(
                    ModBlocks.CHEST,
                    ModBlocks.ITEM_PIPE,
                    ModBlocks.ITEM_PIPE_BRIDGE,
                    ModBlocks.FLUID_PIPE,
                    ModBlocks.FURNACE,
                    ModBlocks.CENTRAL,
                    ModBlocks.CRAFTING_TABLE);
        }
    }

    /** Turns the shaped recipes it receives into recipes that need the previous tier. */
    private record TierOutput(RecipeOutput output, List<ResourceKey<Material>> from) implements RecipeOutput {
        @Override
        public Advancement.Builder advancement() {
            return output.advancement();
        }

        @Override
        public void accept(
                ResourceLocation id, Recipe<?> recipe, AdvancementHolder advancement, ICondition... conditions) {
            ShapedRecipe shaped = (ShapedRecipe) recipe;
            var tier = new TierRecipe(
                    shaped.getGroup(),
                    shaped.category(),
                    shaped.pattern,
                    shaped.getResultItem(RegistryAccess.EMPTY),
                    shaped.showNotification(),
                    from);
            output.accept(id, tier, advancement, conditions);
        }
    }

    private static final class Recipes extends RecipeProvider {
        Recipes(PackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
            super(output, registries);
        }

        /** Whether the item exists in a material, as its section in the material files says. */
        private static boolean exists(Item item, String material) {
            return switch (material) {
                case "leather" -> item == ModItems.CHEST;
                case "obsidian" -> item == ModItems.CHEST || item == ModItems.FURNACE;
                default -> true;
            };
        }

        private static RecipeCategory category(Item item) {
            if (item == ModItems.CHEST
                    || item == ModItems.FURNACE
                    || item == ModItems.CENTRAL
                    || item == ModItems.CRAFTING_TABLE) {
                return RecipeCategory.DECORATIONS;
            }
            return item instanceof BlockItem ? RecipeCategory.REDSTONE : RecipeCategory.MISC;
        }

        /**
         * One tier of an item.
         *
         * @param first what {@code P} stands for in the first tier; the previous tier in the others
         * @param rows {@code #} is the ingredient, {@code N} a netherite ingot
         */
        private static void tier(
                RecipeOutput output,
                Item item,
                int count,
                String material,
                TagKey<Item> ingredient,
                Ingredient first,
                String... rows) {
            List<ResourceKey<Material>> from = PREVIOUS.getOrDefault(material, List.of()).stream()
                    .filter(previous -> exists(item, previous))
                    .map(previous -> ResourceKey.create(Material.REGISTRY, LogiMod.id(previous)))
                    .toList();
            var recipe = ShapedRecipeBuilder.shaped(category(item), of(item, count, material));
            for (String row : rows) {
                recipe.pattern(row);
            }
            if (String.join("", rows).contains("N")) {
                recipe.define('N', Tags.Items.INGOTS_NETHERITE);
            }
            recipe.define('#', ingredient)
                    .define('P', from.isEmpty() ? first : Ingredient.of(item))
                    .unlockedBy(
                            "has_ingredient",
                            has(material.equals("netherite") ? Tags.Items.INGOTS_NETHERITE : ingredient))
                    .save(
                            from.isEmpty() ? output : new TierOutput(output, from),
                            LogiMod.id(BuiltInRegistries.ITEM.getKey(item).getPath() + "/" + material));
        }

        /** Eight of the ingredient around the previous tier. */
        private static void ring(
                RecipeOutput output, Item item, Map<String, TagKey<Item>> ingredients, Ingredient first) {
            ingredients.forEach(
                    (material, ingredient) -> tier(output, item, 1, material, ingredient, first, "###", "#P#", "###"));
            tier(output, item, 1, "netherite", Tags.Items.GEMS_DIAMOND, first, "#N#", "#P#", "###");
        }

        private static void pipe(RecipeOutput output, Item item, Ingredient first) {
            PIPE_INGREDIENTS.forEach(
                    (material, ingredient) -> tier(output, item, 8, material, ingredient, first, "###", "PPP", "###"));
            tier(output, item, 8, "netherite", Tags.Items.GEMS_DIAMOND, first, "#N#", "PPP", "###");
        }

        /** Four of the ingredient around the previous tier. */
        private static void cross(RecipeOutput output, Item item, int count, Ingredient first) {
            PIPE_INGREDIENTS.forEach((material, ingredient) ->
                    tier(output, item, count, material, ingredient, first, " # ", "#P#", " # "));
            tier(output, item, count, "netherite", Tags.Items.GEMS_DIAMOND, first, " N ", "#P#", " # ");
        }

        private static void chestUpgrade(
                RecipeOutput output, String material, TagKey<Item> ingredient, String firstRow) {
            var recipe = ShapedRecipeBuilder.shaped(RecipeCategory.MISC, of(ModItems.CHEST_UPGRADE, 1, material))
                    .pattern(firstRow)
                    .pattern("#W#")
                    .pattern("###")
                    .define('#', ingredient)
                    .define('W', ItemTags.PLANKS);
            if (firstRow.contains("N")) {
                recipe.define('N', Tags.Items.INGOTS_NETHERITE);
            }
            recipe.unlockedBy("has_chest", has(ModItems.CHEST)).save(output, LogiMod.id("chest_upgrade/" + material));
        }

        /** Chest modules have no tier: four iron ingots around the item that gives the module its effect. */
        private static void chestModule(RecipeOutput output, Item module, Item center) {
            ShapedRecipeBuilder.shaped(RecipeCategory.MISC, module)
                    .pattern(" # ")
                    .pattern("#C#")
                    .pattern(" # ")
                    .define('#', Tags.Items.INGOTS_IRON)
                    .define('C', center)
                    .unlockedBy("has_chest", has(ModItems.CHEST))
                    .save(output);
        }

        @Override
        protected void buildRecipes(RecipeOutput output) {
            ring(output, ModItems.CHEST, CHEST_INGREDIENTS, Ingredient.of(Tags.Items.CHESTS_WOODEN));
            // As expensive as the chest: the previous tier is the one already placed.
            CHEST_INGREDIENTS.forEach((material, ingredient) -> {
                if (PREVIOUS.containsKey(material)) {
                    chestUpgrade(output, material, ingredient, "###");
                }
            });
            chestUpgrade(output, "netherite", Tags.Items.GEMS_DIAMOND, "#N#");
            ring(output, ModItems.FURNACE, FURNACE_INGREDIENTS, Ingredient.of(Tags.Items.PLAYER_WORKSTATIONS_FURNACES));

            ring(output, ModItems.CENTRAL, PIPE_INGREDIENTS, Ingredient.of(Tags.Items.ENDER_PEARLS));
            chestModule(output, ModItems.FURNACE_MONITOR_MODULE, Items.FURNACE);
            chestModule(output, ModItems.AUTO_CRAFT_MODULE, Items.CRAFTER);
            ring(output, ModItems.CRAFTING_TABLE, PIPE_INGREDIENTS, Ingredient.of(Items.CRAFTING_TABLE));
            chestModule(output, ModItems.RECIPE_MODULE, Items.CRAFTING_TABLE);

            cross(output, ModItems.SPEED_MODULE, 1, Ingredient.of(Tags.Items.STORAGE_BLOCKS_REDSTONE));
            cross(output, ModItems.EFFICIENCY_MODULE, 1, Ingredient.of(Tags.Items.RODS_BLAZE));
            cross(output, ModItems.DUPLICATION_MODULE, 1, Ingredient.of(Tags.Items.STORAGE_BLOCKS_EMERALD));
            cross(output, ModItems.LAVA_MODULE, 1, Ingredient.of(Tags.Items.BUCKETS_LAVA));
            chestModule(output, ModItems.SORTING_MODULE, Items.COMPARATOR);
            chestModule(output, ModItems.FILTER_MODULE, Items.HOPPER);
            chestModule(output, ModItems.COMPACTING_MODULE, Items.PISTON);

            pipe(output, ModItems.ITEM_PIPE, Ingredient.of(Tags.Items.GLASS_BLOCKS_COLORLESS));
            cross(output, ModItems.ITEM_PIPE_BRIDGE, 4, Ingredient.of(Tags.Items.GLASS_BLOCKS_COLORLESS));
            // The only first tier with two ingredients in the middle: glass and a bucket.
            ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, of(ModItems.FLUID_PIPE, 8, "copper"))
                    .pattern("###")
                    .pattern("GBG")
                    .pattern("###")
                    .define('#', Tags.Items.INGOTS_COPPER)
                    .define('G', Tags.Items.GLASS_BLOCKS_COLORLESS)
                    .define('B', Tags.Items.BUCKETS_EMPTY)
                    .unlockedBy("has_ingredient", has(Tags.Items.INGOTS_COPPER))
                    .save(output, LogiMod.id("fluid_pipe/copper"));
            PIPE_INGREDIENTS.forEach((material, ingredient) -> {
                if (!material.equals("copper")) {
                    tier(output, ModItems.FLUID_PIPE, 8, material, ingredient, Ingredient.EMPTY, "###", "PPP", "###");
                }
            });
            tier(
                    output,
                    ModItems.FLUID_PIPE,
                    8,
                    "netherite",
                    Tags.Items.GEMS_DIAMOND,
                    Ingredient.EMPTY,
                    "#N#",
                    "PPP",
                    "###");
            ShapedRecipeBuilder.shaped(RecipeCategory.TOOLS, ModItems.LINKING_TOOL)
                    .pattern("OEO")
                    .pattern("ENE")
                    .pattern("OEO")
                    .define('O', Tags.Items.OBSIDIANS)
                    .define('E', Items.ENDER_EYE)
                    .define('N', Tags.Items.INGOTS_NETHERITE)
                    .unlockedBy("has_netherite", has(Tags.Items.INGOTS_NETHERITE))
                    .save(output);
            ShapedRecipeBuilder.shaped(RecipeCategory.TOOLS, ModItems.WRENCH)
                    .pattern("# #")
                    .pattern(" # ")
                    .pattern(" # ")
                    .define('#', Tags.Items.INGOTS_IRON)
                    .unlockedBy("has_iron", has(Tags.Items.INGOTS_IRON))
                    .save(output);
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
            tag(BlockTags.MINEABLE_WITH_PICKAXE)
                    .add(
                            ModBlocks.CHEST,
                            ModBlocks.ITEM_PIPE,
                            ModBlocks.ITEM_PIPE_BRIDGE,
                            ModBlocks.FLUID_PIPE,
                            ModBlocks.FURNACE,
                            ModBlocks.CENTRAL,
                            ModBlocks.CRAFTING_TABLE);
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
            tag(ModTags.CHEST_MODULES).add(ModItems.SORTING_MODULE, ModItems.FILTER_MODULE, ModItems.COMPACTING_MODULE);
            tag(ModTags.CENTRAL_MODULES).add(ModItems.FURNACE_MONITOR_MODULE, ModItems.AUTO_CRAFT_MODULE);
            tag(ModTags.WRENCHES).add(ModItems.WRENCH);
        }
    }
}
