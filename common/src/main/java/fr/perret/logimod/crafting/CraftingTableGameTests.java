package fr.perret.logimod.crafting;

import fr.perret.logimod.LogiMod;
import fr.perret.logimod.central.CentralBlockEntity;
import fr.perret.logimod.central.CentralMenu;
import fr.perret.logimod.chest.ChestBlockEntity;
import fr.perret.logimod.material.Material;
import fr.perret.logimod.network.CentralActionPayload.Action;
import fr.perret.logimod.platform.ItemTransfer;
import fr.perret.logimod.registry.ModBlocks;
import fr.perret.logimod.registry.ModComponents;
import fr.perret.logimod.registry.ModItems;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

public final class CraftingTableGameTests {
    private static final String TEMPLATE = LogiMod.MOD_ID + ":empty_wide";
    private static final BlockPos TABLE = new BlockPos(3, 1, 3);

    private static ResourceKey<Material> material(String name) {
        return ResourceKey.create(Material.REGISTRY, LogiMod.id(name));
    }

    private static CraftingTableBlockEntity table(GameTestHelper helper, String material, ItemStack... recipes) {
        helper.setBlock(TABLE, ModBlocks.CRAFTING_TABLE);
        CraftingTableBlockEntity table = helper.getBlockEntity(TABLE);
        table.setMaterial(material(material));
        for (int i = 0; i < recipes.length; i++) {
            table.recipes().setItem(i, recipes[i]);
        }
        return table;
    }

    private static ChestBlockEntity chest(GameTestHelper helper, int x, int z) {
        BlockPos pos = new BlockPos(x, 1, z);
        helper.setBlock(pos, ModBlocks.CHEST);
        ChestBlockEntity chest = helper.getBlockEntity(pos);
        chest.setMaterial(material("iron"));
        return chest;
    }

    private static void pipe(GameTestHelper helper, int x, int z) {
        ItemStack stack = new ItemStack(ModItems.ITEM_PIPE);
        stack.set(ModComponents.MATERIAL, material("iron"));
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        helper.placeAt(player, stack, new BlockPos(x, 0, z), Direction.UP);
    }

    private static void input(GameTestHelper helper, int x, int z, Direction face) {
        ModBlocks.ITEM_PIPE.configure(helper.getLevel(), helper.absolutePos(new BlockPos(x, 1, z)), face);
    }

    /** Items by slot of the grid; null for an empty one. */
    private static ItemStack recipe(GameTestHelper helper, Item... grid) {
        List<ItemStack> items = new ArrayList<>(Collections.nCopies(RecipePattern.GRID, ItemStack.EMPTY));
        for (int i = 0; i < grid.length; i++) {
            items.set(i, grid[i] == null ? ItemStack.EMPTY : new ItemStack(grid[i]));
        }
        ItemStack module = new ItemStack(ModItems.RECIPE_MODULE);
        RecipePattern.assign(module, items, RecipePattern.craft(helper.getLevel(), items));
        return module;
    }

    private static Item[] full(Item item) {
        Item[] grid = new Item[RecipePattern.GRID];
        Arrays.fill(grid, item);
        return grid;
    }

    private static int insert(GameTestHelper helper, ItemStack stack) {
        return ItemTransfer.INSTANCE.insert(helper.getLevel(), helper.absolutePos(TABLE), Direction.UP, stack);
    }

    private static int extract(GameTestHelper helper, Item item) {
        return ItemTransfer.INSTANCE.extract(
                helper.getLevel(), helper.absolutePos(TABLE), Direction.DOWN, new ItemStack(item), 64);
    }

    private static int results(CraftingTableBlockEntity table, Item item) {
        int count = 0;
        for (int i = CraftingTableBlockEntity.INPUTS; i < CraftingTableBlockEntity.SIZE; i++) {
            count += table.getItem(i).is(item) ? table.getItem(i).getCount() : 0;
        }
        return count;
    }

    private static void assertCount(GameTestHelper helper, Container container, Item item, int count) {
        helper.assertValueEqual(container.countItem(item), count, item.toString());
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 200)
    public static void craftsWhatPipesBring(GameTestHelper helper) {
        CraftingTableBlockEntity table = table(helper, "iron", recipe(helper, full(Items.IRON_INGOT)));
        ChestBlockEntity source = chest(helper, 1, 3);
        source.setItem(0, new ItemStack(Items.DIRT, 5));
        source.setItem(1, new ItemStack(Items.IRON_INGOT, 20));
        ChestBlockEntity target = chest(helper, 5, 3);
        pipe(helper, 2, 3);
        pipe(helper, 4, 3);
        input(helper, 2, 3, Direction.WEST);
        input(helper, 4, 3, Direction.WEST);
        helper.succeedWhen(() -> {
            assertCount(helper, target, Items.IRON_BLOCK, 2);
            assertCount(helper, target, Items.IRON_INGOT, 0);
            assertCount(helper, table, Items.IRON_INGOT, 2);
            assertCount(helper, source, Items.DIRT, 5);
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 200)
    public static void chainsItsRecipes(GameTestHelper helper) {
        CraftingTableBlockEntity table = table(
                helper,
                "iron",
                recipe(helper, Items.OAK_LOG),
                recipe(helper, Items.OAK_PLANKS, null, null, Items.OAK_PLANKS));
        table.setItem(0, new ItemStack(Items.OAK_LOG, 2));
        helper.succeedWhen(() -> {
            helper.assertValueEqual(results(table, Items.STICK), 16, "sticks");
            assertCount(helper, table, Items.OAK_PLANKS, 0);
            assertCount(helper, table, Items.OAK_LOG, 0);
        });
    }

    /** Ingots to blocks and back: nothing gained, and it stops. */
    @GameTest(template = TEMPLATE, timeoutTicks = 200)
    public static void compactingGivesNothingMore(GameTestHelper helper) {
        CraftingTableBlockEntity table =
                table(helper, "netherite", recipe(helper, full(Items.IRON_INGOT)), recipe(helper, Items.IRON_BLOCK));
        table.setItem(0, new ItemStack(Items.IRON_INGOT, 20));
        helper.runAfterDelay(60, () -> {
            helper.assertValueEqual(results(table, Items.IRON_INGOT), 18, "ingots out");
            assertCount(helper, table, Items.IRON_INGOT, 20);
            assertCount(helper, table, Items.IRON_BLOCK, 0);
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE)
    public static void givesBackTheBuckets(GameTestHelper helper) {
        CraftingTableBlockEntity table = table(
                helper,
                "netherite",
                recipe(
                        helper,
                        Items.MILK_BUCKET,
                        Items.MILK_BUCKET,
                        Items.MILK_BUCKET,
                        Items.SUGAR,
                        Items.EGG,
                        Items.SUGAR,
                        Items.WHEAT,
                        Items.WHEAT,
                        Items.WHEAT));
        // Pipes may bring the three buckets, though each fills a slot.
        for (int i = 0; i < 3; i++) {
            helper.assertValueEqual(insert(helper, new ItemStack(Items.MILK_BUCKET)), 1, "milk accepted");
        }
        insert(helper, new ItemStack(Items.SUGAR, 2));
        insert(helper, new ItemStack(Items.EGG));
        insert(helper, new ItemStack(Items.WHEAT, 3));
        helper.succeedWhen(() -> {
            helper.assertValueEqual(results(table, Items.CAKE), 1, "cake");
            helper.assertValueEqual(results(table, Items.BUCKET), 3, "buckets");
            assertCount(helper, table, Items.MILK_BUCKET, 0);
        });
    }

    @GameTest(template = TEMPLATE)
    public static void aFullTableKeepsItsIngredients(GameTestHelper helper) {
        CraftingTableBlockEntity table = table(helper, "netherite", recipe(helper, full(Items.IRON_INGOT)));
        for (int i = CraftingTableBlockEntity.INPUTS; i < CraftingTableBlockEntity.SIZE; i++) {
            table.setItem(i, new ItemStack(Items.DIRT, 64));
        }
        table.setItem(0, new ItemStack(Items.IRON_INGOT, 9));
        helper.runAfterDelay(20, () -> {
            assertCount(helper, table, Items.IRON_INGOT, 9);
            helper.assertValueEqual(extract(helper, Items.DIRT), 64, "room made");
            helper.runAfterDelay(20, () -> {
                helper.assertValueEqual(results(table, Items.IRON_BLOCK), 1, "crafted once there is room");
                helper.succeed();
            });
        });
    }

    @GameTest(template = TEMPLATE)
    public static void pipesOnlyFillTheirShare(GameTestHelper helper) {
        CraftingTableBlockEntity table = table(helper, "iron", recipe(helper, Items.COAL, null, null, Items.STICK));
        helper.assertValueEqual(insert(helper, new ItemStack(Items.DIRT)), 0, "not an ingredient");
        int sticks = 0;
        for (int i = 0; i < 30; i++) {
            sticks += insert(helper, new ItemStack(Items.STICK, 64));
        }
        helper.assertValueEqual(sticks, 128, "two stacks of sticks");
        helper.assertValueEqual(insert(helper, new ItemStack(Items.COAL, 5)), 5, "room left for coal");
        helper.assertValueEqual(extract(helper, Items.STICK), 0, "ingredients stay");
        helper.succeedWhen(() -> helper.assertValueEqual(results(table, Items.TORCH), 4, "torches"));
    }

    @GameTest(template = TEMPLATE)
    public static void changingTheRecipeFreesTheIngredients(GameTestHelper helper) {
        CraftingTableBlockEntity table = table(helper, "iron", recipe(helper, full(Items.IRON_INGOT)));
        insert(helper, new ItemStack(Items.IRON_INGOT, 5));
        table.recipes().setItem(0, recipe(helper, full(Items.GOLD_INGOT)));
        helper.assertValueEqual(extract(helper, Items.IRON_INGOT), 5, "old ingredients");
        helper.assertValueEqual(insert(helper, new ItemStack(Items.IRON_INGOT)), 0, "no longer accepted");
        insert(helper, new ItemStack(Items.GOLD_INGOT, 9));
        helper.succeedWhen(() -> helper.assertValueEqual(results(table, Items.GOLD_BLOCK), 1, "new recipe"));
    }

    @GameTest(template = TEMPLATE)
    public static void speedModulesShortenTheCooldown(GameTestHelper helper) {
        CraftingTableBlockEntity table = table(helper, "iron", recipe(helper, full(Items.IRON_INGOT)));
        helper.assertValueEqual(table.cooldownTicks(), 20, "iron");
        ItemStack module = new ItemStack(ModItems.SPEED_MODULE);
        module.set(ModComponents.MATERIAL, material("netherite"));
        table.modules().setItem(0, module);
        helper.assertValueEqual(table.cooldownTicks(), 13, "iron with a netherite module");
        table.setItem(0, new ItemStack(Items.IRON_INGOT, 64));
        // Crafts at ticks 0, 13 and 26, give or take the tick of the test.
        helper.runAfterDelay(34, () -> {
            helper.assertValueEqual(results(table, Items.IRON_BLOCK), 3, "blocks");
            helper.succeed();
        });
    }

    /** The result saved in a module is only shown: a forged one gives nothing. */
    @GameTest(template = TEMPLATE)
    public static void aForgedModuleCraftsTheRealRecipe(GameTestHelper helper) {
        ItemStack forged = new ItemStack(ModItems.RECIPE_MODULE);
        List<ItemStack> grid = new ArrayList<>(Collections.nCopies(RecipePattern.GRID, ItemStack.EMPTY));
        grid.set(0, new ItemStack(Items.OAK_LOG));
        RecipePattern.assign(forged, grid, new ItemStack(Items.NETHERITE_BLOCK, 64));
        ItemStack invalid = new ItemStack(ModItems.RECIPE_MODULE);
        grid.set(0, new ItemStack(Items.DIRT));
        RecipePattern.assign(invalid, grid, new ItemStack(Items.DIAMOND));
        CraftingTableBlockEntity table = table(helper, "netherite", forged, invalid);
        table.setItem(0, new ItemStack(Items.OAK_LOG));
        table.setItem(1, new ItemStack(Items.DIRT));
        helper.runAfterDelay(20, () -> {
            helper.assertValueEqual(results(table, Items.OAK_PLANKS), 4, "planks");
            assertCount(helper, table, Items.NETHERITE_BLOCK, 0);
            assertCount(helper, table, Items.DIAMOND, 0);
            assertCount(helper, table, Items.DIRT, 1);
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE)
    public static void theModuleGridTakesNothing(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack module = new ItemStack(ModItems.RECIPE_MODULE);
        player.setItemInHand(InteractionHand.MAIN_HAND, module);
        player.getInventory().setItem(9, new ItemStack(Items.OAK_PLANKS, 5));
        RecipeModuleMenu menu = RecipeModuleMenu.server(1, player.getInventory(), InteractionHand.MAIN_HAND);
        menu.setCarried(new ItemStack(Items.OAK_PLANKS, 7));
        menu.clicked(0, 0, ClickType.PICKUP, player);
        helper.assertTrue(menu.getSlot(RecipeModuleMenu.RESULT).getItem().is(Items.OAK_BUTTON), "one plank: a button");
        menu.clicked(3, 0, ClickType.PICKUP, player);
        helper.assertValueEqual(menu.getCarried().getCount(), 7, "cursor untouched");
        helper.assertTrue(menu.getSlot(RecipeModuleMenu.RESULT).getItem().is(Items.STICK), "two planks: sticks");
        // The result cannot be taken, whatever the click.
        menu.setCarried(ItemStack.EMPTY);
        for (ClickType type : ClickType.values()) {
            menu.clicked(RecipeModuleMenu.RESULT, 0, type, player);
        }
        helper.assertTrue(menu.getCarried().isEmpty(), "result not taken");
        assertCount(helper, player.getInventory(), Items.STICK, 0);
        helper.assertTrue(RecipePattern.of(module).orElseThrow().result().is(Items.STICK), "written to the module");

        menu.quickMoveStack(player, RecipeModuleMenu.RESULT + 1);
        assertCount(helper, player.getInventory(), Items.OAK_PLANKS, 5);
        for (int i = 0; i < RecipePattern.GRID; i++) {
            menu.clicked(i, 0, ClickType.PICKUP, player);
        }
        helper.assertTrue(
                ItemStack.isSameItemSameComponents(module, new ItemStack(ModItems.RECIPE_MODULE)),
                "cleared: stacks with a new module");
        helper.assertTrue(menu.stillValid(player), "still held");
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        helper.assertFalse(menu.stillValid(player), "closes with the module gone");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void shiftClickSortsTheItems(GameTestHelper helper) {
        CraftingTableBlockEntity table = table(helper, "copper", recipe(helper, full(Items.IRON_INGOT)));
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.getInventory().setItem(9, recipe(helper, Items.OAK_LOG));
        player.getInventory().setItem(10, recipe(helper, Items.IRON_BLOCK));
        ItemStack speed = new ItemStack(ModItems.SPEED_MODULE);
        speed.set(ModComponents.MATERIAL, material("iron"));
        player.getInventory().setItem(11, speed);
        player.getInventory().setItem(12, new ItemStack(Items.IRON_INGOT, 5));
        player.getInventory().setItem(13, new ItemStack(Items.DIRT, 5));
        CraftingTableMenu menu = CraftingTableMenu.server(1, player.getInventory(), table);
        for (int i = 0; i < 5; i++) {
            menu.quickMoveStack(player, CraftingTableMenu.PLAYER_START + i);
        }
        helper.assertFalse(table.recipes().getItem(1).isEmpty(), "second recipe");
        assertCount(helper, player.getInventory(), ModItems.RECIPE_MODULE, 1);
        assertCount(helper, table.modules(), ModItems.SPEED_MODULE, 1);
        assertCount(helper, table, Items.IRON_INGOT, 5);
        assertCount(helper, player.getInventory(), Items.DIRT, 5);
        helper.succeed();
    }

    /** A terminal at x = 0, pipes from 1 to 2, a chest beside them and the table at their end. */
    private static CentralMenu terminal(GameTestHelper helper, Player player) {
        BlockPos pos = new BlockPos(0, 1, 3);
        helper.setBlock(pos, ModBlocks.CENTRAL);
        CentralBlockEntity central = helper.getBlockEntity(pos);
        central.setMaterial(material("iron"));
        central.modules().setItem(0, new ItemStack(ModItems.AUTO_CRAFT_MODULE));
        pipe(helper, 1, 3);
        pipe(helper, 2, 3);
        return CentralMenu.server(1, player.getInventory(), central);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 300)
    public static void aTerminalOrdersCrafts(GameTestHelper helper) {
        CraftingTableBlockEntity table = table(helper, "netherite", recipe(helper, full(Items.IRON_INGOT)));
        ChestBlockEntity chest = chest(helper, 1, 2);
        chest.setItem(0, new ItemStack(Items.IRON_INGOT, 20));
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        CentralMenu menu = terminal(helper, player);
        // The menu only counts by itself for a real player.
        menu.update();
        helper.assertValueEqual(menu.crafts().size(), 1, "recipes shown");
        helper.assertValueEqual(menu.inventories().sources().size(), 1, "the table is not storage");
        for (int i = 0; i < 3; i++) {
            menu.act(player, Action.CRAFT, 0);
        }
        menu.act(player, Action.CRAFT, 1);
        helper.assertValueEqual(table.ordered(0), 3, "ordered");
        helper.runAfterDelay(60, () -> {
            assertCount(helper, chest, Items.IRON_BLOCK, 2);
            assertCount(helper, chest, Items.IRON_INGOT, 2);
            helper.assertValueEqual(table.ordered(0), 1, "waits for ingots");
            helper.assertTrue(table.isEmpty(), "nothing kept in the table");
            chest.setItem(5, new ItemStack(Items.IRON_INGOT, 64));
            helper.runAfterDelay(60, () -> {
                assertCount(helper, chest, Items.IRON_BLOCK, 3);
                helper.assertValueEqual(table.ordered(0), 0, "done");
                assertCount(helper, chest, Items.IRON_INGOT, 57);
                helper.succeed();
            });
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 300)
    public static void ordersOfSeveralStepsWaitForEachOther(GameTestHelper helper) {
        CraftingTableBlockEntity table = table(
                helper,
                "netherite",
                recipe(helper, Items.OAK_PLANKS, null, null, Items.OAK_PLANKS),
                recipe(helper, Items.OAK_LOG));
        ChestBlockEntity chest = chest(helper, 1, 2);
        chest.setItem(0, new ItemStack(Items.OAK_LOG, 3));
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        CentralMenu menu = terminal(helper, player);
        menu.update();
        menu.act(player, Action.CRAFT, 0);
        menu.act(player, Action.CRAFT, 1);
        helper.succeedWhen(() -> {
            assertCount(helper, chest, Items.STICK, 4);
            assertCount(helper, chest, Items.OAK_PLANKS, 2);
            assertCount(helper, chest, Items.OAK_LOG, 2);
            helper.assertValueEqual(table.ordered(0) + table.ordered(1), 0, "all done");
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 200)
    public static void ordersCanBeCancelled(GameTestHelper helper) {
        CraftingTableBlockEntity table =
                table(helper, "netherite", recipe(helper, full(Items.IRON_INGOT)), recipe(helper, Items.OAK_LOG));
        ChestBlockEntity chest = chest(helper, 1, 2);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        CentralMenu menu = terminal(helper, player);
        menu.update();
        menu.act(player, Action.CRAFT_STACK, 0);
        helper.assertValueEqual(table.ordered(0), 64, "a stack of blocks");
        menu.act(player, Action.CRAFT_STACK, 1);
        helper.assertValueEqual(table.ordered(1), 16, "a stack of planks");
        menu.act(player, Action.CANCEL_CRAFT, 0);
        helper.assertValueEqual(table.ordered(0), 0, "cancelled");
        table.recipes().setItem(1, recipe(helper, Items.BIRCH_LOG));
        helper.assertValueEqual(table.ordered(1), 0, "another recipe");
        // Without its terminal, a table forgets the orders.
        table.order(helper.absolutePos(new BlockPos(0, 1, 3)), 1, 5);
        helper.setBlock(new BlockPos(0, 1, 3), Blocks.AIR);
        chest.setItem(0, new ItemStack(Items.BIRCH_LOG, 5));
        helper.runAfterDelay(30, () -> {
            helper.assertValueEqual(table.ordered(1), 0, "terminal gone");
            assertCount(helper, chest, Items.BIRCH_LOG, 5);
            helper.succeed();
        });
    }

    /** A full network does not lose the result: the table keeps it. */
    @GameTest(template = TEMPLATE, timeoutTicks = 200)
    public static void anOrderNeverLosesItsResult(GameTestHelper helper) {
        CraftingTableBlockEntity table = table(helper, "netherite", recipe(helper, Items.IRON_BLOCK));
        ChestBlockEntity chest = chest(helper, 1, 2);
        for (int i = 0; i < chest.getContainerSize(); i++) {
            chest.setItem(i, new ItemStack(Items.IRON_BLOCK, 64));
        }
        ItemStack filter = new ItemStack(ModItems.FILTER_MODULE);
        filter.set(
                ModComponents.FILTER,
                List.of(BuiltInRegistries.ITEM.getResourceKey(Items.IRON_BLOCK).orElseThrow()));
        chest.modules().setItem(0, filter);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        CentralMenu menu = terminal(helper, player);
        menu.update();
        // More than the 64 crafts whose results fill the table.
        for (int i = 0; i < 10; i++) {
            menu.act(player, Action.CRAFT_STACK, 0);
        }
        helper.assertValueEqual(table.ordered(0), 80, "ordered");
        helper.runAfterDelay(100, () -> {
            helper.assertValueEqual(results(table, Items.IRON_INGOT) % 9, 0, "whole crafts");
            int crafted = 80 - table.ordered(0);
            helper.assertTrue(crafted > 0, "some were crafted");
            helper.assertValueEqual(results(table, Items.IRON_INGOT), crafted * 9, "every result kept");
            assertCount(helper, chest, Items.IRON_BLOCK, chest.getContainerSize() * 64 - crafted);
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE)
    public static void isSavedWithItsContents(GameTestHelper helper) {
        CraftingTableBlockEntity table = table(helper, "gold", recipe(helper, full(Items.IRON_INGOT)));
        table.setItem(0, new ItemStack(Items.IRON_INGOT, 5));
        table.setItem(CraftingTableBlockEntity.INPUTS, new ItemStack(Items.IRON_BLOCK, 3));
        table.order(helper.absolutePos(new BlockPos(0, 1, 3)), 0, 7);
        var registries = helper.getLevel().registryAccess();
        CraftingTableBlockEntity copy = new CraftingTableBlockEntity(table.getBlockPos(), table.getBlockState());
        copy.setLevel(helper.getLevel());
        copy.loadWithComponents(table.saveWithoutMetadata(registries), registries);
        helper.assertValueEqual(copy.materialKey(), material("gold"), "material");
        helper.assertValueEqual(copy.ordered(0), 7, "orders");
        helper.assertTrue(copy.pattern(0).result().is(Items.IRON_BLOCK), "recipe");
        assertCount(helper, copy, Items.IRON_INGOT, 5);
        helper.assertValueEqual(results(copy, Items.IRON_BLOCK), 3, "results");

        helper.getLevel().destroyBlock(helper.absolutePos(TABLE), true);
        for (Item item : List.of(ModItems.CRAFTING_TABLE, ModItems.RECIPE_MODULE, Items.IRON_INGOT, Items.IRON_BLOCK)) {
            helper.assertItemEntityPresent(item, TABLE, 2.0);
        }
        helper.succeed();
    }
}
