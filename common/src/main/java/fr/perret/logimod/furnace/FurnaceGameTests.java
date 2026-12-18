package fr.perret.logimod.furnace;

import fr.perret.logimod.LogiMod;
import fr.perret.logimod.material.Material;
import fr.perret.logimod.platform.ItemTransfer;
import fr.perret.logimod.registry.ModBlocks;
import fr.perret.logimod.registry.ModComponents;
import fr.perret.logimod.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;

public final class FurnaceGameTests {
    private static final String TEMPLATE = LogiMod.MOD_ID + ":empty";
    private static final BlockPos POS = new BlockPos(1, 1, 1);
    private static final int INPUT = 0;
    private static final int FUEL = 1;
    private static final int RESULT = 2;

    private static ResourceKey<Material> material(String name) {
        return ResourceKey.create(Material.REGISTRY, LogiMod.id(name));
    }

    private static FurnaceBlockEntity furnace(GameTestHelper helper, String material) {
        helper.setBlock(POS, ModBlocks.FURNACE);
        FurnaceBlockEntity furnace = helper.getBlockEntity(POS);
        furnace.setMaterial(material(material));
        return furnace;
    }

    private static ItemStack module(Item item, String material) {
        ItemStack stack = new ItemStack(item);
        stack.set(ModComponents.MATERIAL, material(material));
        return stack;
    }

    private static void assertResult(GameTestHelper helper, FurnaceBlockEntity furnace, Item item, int count) {
        ItemStack result = furnace.getItem(RESULT);
        helper.assertTrue(result.is(item), "result is " + item + " but was " + result);
        helper.assertValueEqual(result.getCount(), count, "result count");
    }

    /** Netherite: speed 5, so 40 ticks per item instead of 200. */
    @GameTest(template = TEMPLATE, timeoutTicks = 60)
    public static void cooksAtTheSpeedOfItsMaterial(GameTestHelper helper) {
        FurnaceBlockEntity furnace = furnace(helper, "netherite");
        furnace.setItem(INPUT, new ItemStack(Items.SAND));
        furnace.setItem(FUEL, new ItemStack(Items.COAL));

        helper.runAtTickTime(30, () -> {
            helper.assertTrue(furnace.getItem(RESULT).isEmpty(), "not cooked yet");
            helper.assertTrue(helper.getBlockState(POS).getValue(FurnaceBlock.LIT), "lit");
        });
        helper.succeedWhen(() -> assertResult(helper, furnace, Items.GLASS, 1));
    }

    /** A stick (100) cooks half an item in a vanilla furnace; netherite makes it last 3 times longer: 1.5 items. */
    @GameTest(template = TEMPLATE)
    public static void fuelLastsAsLongAsItsMaterialSays(GameTestHelper helper) {
        FurnaceBlockEntity furnace = furnace(helper, "netherite");
        furnace.setItem(INPUT, new ItemStack(Items.SAND, 3));
        furnace.setItem(FUEL, new ItemStack(Items.STICK));

        helper.runAfterDelay(90, () -> {
            assertResult(helper, furnace, Items.GLASS, 1);
            helper.assertValueEqual(furnace.getItem(INPUT).getCount(), 2, "sand left");
            helper.assertFalse(helper.getBlockState(POS).getValue(FurnaceBlock.LIT), "lit");
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE)
    public static void duplicationDoublesOres(GameTestHelper helper) {
        FurnaceBlockEntity furnace = furnace(helper, "netherite");
        furnace.modules().setItem(0, module(ModItems.DUPLICATION_MODULE, "netherite"));
        furnace.setItem(INPUT, new ItemStack(Items.RAW_IRON, 1));
        furnace.setItem(FUEL, new ItemStack(Items.COAL));

        helper.runAfterDelay(45, () -> {
            assertResult(helper, furnace, Items.IRON_INGOT, 2);
            furnace.setItem(RESULT, ItemStack.EMPTY);
            furnace.setItem(INPUT, new ItemStack(Items.DEEPSLATE_GOLD_ORE, 1));
        });
        helper.succeedWhen(() -> assertResult(helper, furnace, Items.GOLD_INGOT, 2));
    }

    @GameTest(template = TEMPLATE)
    public static void duplicationIgnoresEverythingButOres(GameTestHelper helper) {
        FurnaceBlockEntity furnace = furnace(helper, "netherite");
        furnace.modules().setItem(0, module(ModItems.DUPLICATION_MODULE, "netherite"));
        furnace.setItem(INPUT, new ItemStack(Items.SAND, 1));
        furnace.setItem(FUEL, new ItemStack(Items.COAL));

        helper.runAfterDelay(60, () -> {
            assertResult(helper, furnace, Items.GLASS, 1);
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE)
    public static void aFullOutputStopsTheFurnace(GameTestHelper helper) {
        FurnaceBlockEntity furnace = furnace(helper, "netherite");
        furnace.modules().setItem(0, module(ModItems.DUPLICATION_MODULE, "netherite"));
        furnace.setItem(INPUT, new ItemStack(Items.RAW_IRON, 2));
        furnace.setItem(FUEL, new ItemStack(Items.COAL));
        furnace.setItem(RESULT, new ItemStack(Items.IRON_INGOT, 63));

        helper.runAfterDelay(95, () -> {
            assertResult(helper, furnace, Items.IRON_INGOT, 64);
            helper.assertValueEqual(furnace.getItem(INPUT).getCount(), 1, "raw iron left");
            helper.succeed();
        });
    }

    /** Copper: speed 1.25 and one module slot; a copper speed module multiplies by 1.1. */
    @GameTest(template = TEMPLATE)
    public static void onlyModulesInActiveSlotsCount(GameTestHelper helper) {
        FurnaceBlockEntity furnace = furnace(helper, "copper");
        helper.assertValueEqual(furnace.stats().speed(), 1.25F, "speed without module");

        furnace.modules().setItem(0, module(ModItems.SPEED_MODULE, "copper"));
        furnace.modules().setItem(1, module(ModItems.SPEED_MODULE, "copper"));

        helper.assertValueEqual(furnace.stats().speed(), 1.25F * 1.1F, "speed with one active module");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void shiftClickMovesModules(GameTestHelper helper) {
        FurnaceBlockEntity furnace = furnace(helper, "iron");
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.getInventory().setItem(0, module(ModItems.SPEED_MODULE, "iron"));
        var menu = furnace.createMenu(0, player.getInventory(), player);

        int hotbarSlot = FurnaceMenu.MODULE_START - 9;
        menu.quickMoveStack(player, hotbarSlot);
        helper.assertTrue(furnace.modules().getItem(0).is(ModItems.SPEED_MODULE), "module in the furnace");
        helper.assertTrue(player.getInventory().getItem(0).isEmpty(), "hotbar emptied");

        menu.quickMoveStack(player, FurnaceMenu.MODULE_START);
        helper.assertTrue(furnace.modules().isEmpty(), "module back");
        helper.assertValueEqual(player.getInventory().countItem(ModItems.SPEED_MODULE), 1, "modules of the player");

        helper.assertFalse(
                menu.getSlot(FurnaceMenu.MODULE_START).mayPlace(new ItemStack(Items.DIAMOND)), "diamond is no module");
        helper.assertFalse(menu.getSlot(FurnaceMenu.MODULE_START + 2).isActive(), "iron furnace has two module slots");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void breakingDropsContentsModulesAndFurnace(GameTestHelper helper) {
        FurnaceBlockEntity furnace = furnace(helper, "gold");
        furnace.setItem(INPUT, new ItemStack(Items.SAND));
        furnace.modules().setItem(0, module(ModItems.EFFICIENCY_MODULE, "diamond"));

        // GameTestHelper.destroyBlock skips the loot table.
        helper.getLevel().destroyBlock(helper.absolutePos(POS), true);

        helper.assertItemEntityPresent(Items.SAND, POS, 2.0);
        helper.assertItemEntityPresent(ModItems.EFFICIENCY_MODULE, POS, 2.0);
        boolean furnaceDropped = helper.getEntities(EntityType.ITEM, POS, 2.0).stream()
                .map(ItemEntity::getItem)
                .anyMatch(stack ->
                        stack.is(ModItems.FURNACE) && material("gold").equals(stack.get(ModComponents.MATERIAL)));
        helper.assertTrue(furnaceDropped, "gold furnace item dropped");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void savesMaterialAndModules(GameTestHelper helper) {
        FurnaceBlockEntity furnace = furnace(helper, "gold");
        furnace.modules().setItem(1, module(ModItems.SPEED_MODULE, "gold"));
        var registries = helper.getLevel().registryAccess();

        var copy = new FurnaceBlockEntity(furnace.getBlockPos(), furnace.getBlockState());
        copy.loadWithComponents(furnace.saveWithoutMetadata(registries), registries);

        helper.assertValueEqual(copy.materialKey(), material("gold"), "material");
        helper.assertTrue(copy.modules().getItem(1).is(ModItems.SPEED_MODULE), "module");
        helper.succeed();
    }

    /** What pipes use: ore from above reaches the input, and the result leaves from below. */
    @GameTest(template = TEMPLATE)
    public static void pipesReachTheFurnaceBySide(GameTestHelper helper) {
        FurnaceBlockEntity furnace = furnace(helper, "iron");
        BlockPos chestPos = POS.above();
        helper.setBlock(chestPos, Blocks.CHEST);
        ChestBlockEntity chest = helper.getBlockEntity(chestPos);
        chest.setItem(0, new ItemStack(Items.RAW_IRON, 4));
        var level = helper.getLevel();
        BlockPos from = helper.absolutePos(chestPos);
        BlockPos to = helper.absolutePos(POS);

        ItemTransfer.INSTANCE.move(level, from, Direction.DOWN, to, Direction.UP, 4);
        helper.assertValueEqual(furnace.getItem(INPUT).getCount(), 4, "raw iron in the furnace");

        furnace.setItem(RESULT, new ItemStack(Items.IRON_INGOT, 3));
        ItemTransfer.INSTANCE.move(level, to, Direction.DOWN, from, Direction.UP, 64);
        helper.assertValueEqual(chest.countItem(Items.IRON_INGOT), 3, "ingots taken from below");
        helper.assertValueEqual(chest.countItem(Items.RAW_IRON), 0, "raw iron stays in the furnace");
        helper.succeed();
    }
}
