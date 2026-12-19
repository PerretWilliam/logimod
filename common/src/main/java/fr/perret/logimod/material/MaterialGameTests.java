package fr.perret.logimod.material;

import fr.perret.logimod.LogiMod;
import fr.perret.logimod.chest.ChestBlockEntity;
import fr.perret.logimod.registry.ModBlocks;
import fr.perret.logimod.registry.ModComponents;
import fr.perret.logimod.registry.ModItems;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;

public final class MaterialGameTests {
    private static final BlockPos POS = new BlockPos(1, 1, 1);

    @GameTest(template = LogiMod.MOD_ID + ":empty")
    public static void colorComesFromDataPack(GameTestHelper helper) {
        helper.setBlock(POS, ModBlocks.CHEST);
        ChestBlockEntity chest = helper.getBlockEntity(POS);

        chest.setMaterial(ResourceKey.create(Material.REGISTRY, LogiMod.id("iron")));

        // Value from data/logimod/logimod/material/iron.json.
        helper.assertValueEqual(chest.color(), 0xD8D8D8, "iron color");
        helper.succeed();
    }

    @GameTest(template = LogiMod.MOD_ID + ":empty")
    public static void unknownMaterialFallsBackToDefaultColor(GameTestHelper helper) {
        helper.setBlock(POS, ModBlocks.CHEST);
        ChestBlockEntity chest = helper.getBlockEntity(POS);

        chest.setMaterial(ResourceKey.create(Material.REGISTRY, LogiMod.id("missing")));

        helper.assertValueEqual(chest.color(), Material.DEFAULT_COLOR, "default color");
        helper.assertValueEqual(chest.getContainerSize(), 0, "size without a chest section");
        helper.succeed();
    }

    private static ItemStack item(Item item, String material) {
        ItemStack stack = new ItemStack(item);
        stack.set(ModComponents.MATERIAL, ResourceKey.create(Material.REGISTRY, LogiMod.id(material)));
        return stack;
    }

    private static ItemStack craft(GameTestHelper helper, ItemStack middle, Item around) {
        List<ItemStack> grid = new ArrayList<>(Collections.nCopies(9, new ItemStack(around)));
        grid.set(4, middle);
        var input = CraftingInput.of(3, 3, grid);
        return helper.getLevel()
                .getRecipeManager()
                .getRecipeFor(RecipeType.CRAFTING, input, helper.getLevel())
                .map(recipe -> recipe.value().assemble(input, helper.getLevel().registryAccess()))
                .orElse(ItemStack.EMPTY);
    }

    @GameTest(template = LogiMod.MOD_ID + ":empty")
    public static void craftingATierNeedsThePreviousOne(GameTestHelper helper) {
        for (Item item : List.of(ModItems.CHEST, ModItems.FURNACE)) {
            ItemStack gold = craft(helper, item(item, "iron"), Items.GOLD_INGOT);
            helper.assertTrue(ItemStack.isSameItemSameComponents(gold, item(item, "gold")), "iron to gold");
            helper.assertTrue(
                    craft(helper, item(item, "copper"), Items.GOLD_INGOT).isEmpty(), "no skipped tier");
            helper.assertTrue(
                    craft(helper, new ItemStack(item), Items.GOLD_INGOT).isEmpty(), "no material");
        }
        helper.assertTrue(
                craft(helper, new ItemStack(Items.CHEST), Items.GOLD_INGOT).isEmpty(), "no wooden chest");
        helper.assertFalse(
                craft(helper, new ItemStack(Items.CHEST), Items.LEATHER).isEmpty(), "first tier");
        helper.succeed();
    }

    /** The recipe of a chest and the upgrade of a placed one follow the same order. */
    @GameTest(template = LogiMod.MOD_ID + ":empty")
    public static void chestRecipesAndUpgradesAgree(GameTestHelper helper) {
        var materials = helper.getLevel().registryAccess().registryOrThrow(Material.REGISTRY);
        int tiers = 0;
        for (var entry : helper.getLevel().getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING)) {
            if (entry.value() instanceof TierRecipe recipe) {
                ItemStack result = recipe.getResultItem(helper.getLevel().registryAccess());
                boolean showsTier = recipe.getIngredients().stream()
                        .flatMap(ingredient -> Arrays.stream(ingredient.getItems()))
                        .anyMatch(stack -> stack.is(result.getItem()) && stack.has(ModComponents.MATERIAL));
                helper.assertTrue(showsTier, entry.id() + " shows the previous tier");
                if (result.is(ModItems.CHEST)) {
                    var chest = materials
                            .getOrThrow(result.get(ModComponents.MATERIAL))
                            .chest();
                    helper.assertValueEqual(
                            recipe.from(),
                            chest.orElseThrow().upgradesFrom(),
                            entry.id().toString());
                    tiers++;
                }
            }
        }
        helper.assertValueEqual(tiers, 6, "chest tiers above the first");
        helper.succeed();
    }
}
