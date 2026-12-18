package fr.perret.logimod.chest;

import fr.perret.logimod.LogiMod;
import fr.perret.logimod.material.Material;
import fr.perret.logimod.platform.ItemTransfer;
import fr.perret.logimod.registry.ModBlocks;
import fr.perret.logimod.registry.ModComponents;
import fr.perret.logimod.registry.ModItems;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.HopperBlockEntity;

public final class ChestGameTests {
    private static final String TEMPLATE = LogiMod.MOD_ID + ":empty";
    private static final BlockPos BOTTOM = new BlockPos(1, 1, 1);
    private static final BlockPos TOP = BOTTOM.above();

    private static ChestBlockEntity chest(GameTestHelper helper, BlockPos pos, String material) {
        helper.setBlock(pos, ModBlocks.CHEST);
        ChestBlockEntity chest = helper.getBlockEntity(pos);
        chest.setMaterial(ResourceKey.create(Material.REGISTRY, LogiMod.id(material)));
        return chest;
    }

    @GameTest(template = TEMPLATE)
    public static void sizeComesFromMaterial(GameTestHelper helper) {
        ChestBlockEntity chest = chest(helper, BOTTOM, "gold");

        helper.assertValueEqual(chest.getContainerSize(), 81, "gold chest slots");
        helper.assertValueEqual(chest.modules().getContainerSize(), 2, "gold chest module slots");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void hopperFillsChest(GameTestHelper helper) {
        ChestBlockEntity chest = chest(helper, BOTTOM, "iron");
        helper.setBlock(TOP, Blocks.HOPPER);
        HopperBlockEntity hopper = helper.getBlockEntity(TOP);
        hopper.setItem(0, new ItemStack(Items.DIAMOND));

        helper.succeedWhen(() -> helper.assertValueEqual(chest.countItem(Items.DIAMOND), 1, "diamonds in chest"));
    }

    @GameTest(template = TEMPLATE)
    public static void hopperEmptiesChest(GameTestHelper helper) {
        ChestBlockEntity chest = chest(helper, TOP, "iron");
        chest.setItem(53, new ItemStack(Items.DIAMOND));
        helper.setBlock(BOTTOM, Blocks.HOPPER);
        HopperBlockEntity hopper = helper.getBlockEntity(BOTTOM);

        helper.succeedWhen(() -> helper.assertValueEqual(hopper.countItem(Items.DIAMOND), 1, "diamonds in hopper"));
    }

    @GameTest(template = TEMPLATE)
    public static void breakingDropsContentsAndChest(GameTestHelper helper) {
        ChestBlockEntity chest = chest(helper, BOTTOM, "gold");
        chest.setItem(80, new ItemStack(Items.DIAMOND));

        // GameTestHelper.destroyBlock skips the loot table.
        helper.getLevel().destroyBlock(helper.absolutePos(BOTTOM), true);

        helper.assertItemEntityPresent(Items.DIAMOND, BOTTOM, 2.0);
        boolean goldChestDropped = helper.getEntities(EntityType.ITEM, BOTTOM, 2.0).stream()
                .map(ItemEntity::getItem)
                .anyMatch(stack -> stack.is(ModItems.CHEST)
                        && LogiMod.id("gold")
                                .equals(stack.get(ModComponents.MATERIAL).location()));
        helper.assertTrue(goldChestDropped, "gold chest item dropped");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void menuShowsTheSelectedPage(GameTestHelper helper) {
        ChestBlockEntity chest = chest(helper, BOTTOM, "gold");
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ChestMenu menu = ChestMenu.server(0, player.getInventory(), chest);

        menu.clickMenuButton(player, ChestMenu.NEXT_PAGE_BUTTON);
        menu.getSlot(0).set(new ItemStack(Items.DIAMOND));

        helper.assertValueEqual(menu.page(), 1, "page");
        helper.assertTrue(chest.getItem(54).is(Items.DIAMOND), "first slot of page 2 is inventory slot 54");
        helper.assertFalse(menu.getSlot(27).isActive(), "slot past the end of the inventory is hidden");
        menu.clickMenuButton(player, ChestMenu.NEXT_PAGE_BUTTON);
        helper.assertValueEqual(menu.page(), 1, "page stays on the last page");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void shiftClickFillsOtherPages(GameTestHelper helper) {
        ChestBlockEntity chest = chest(helper, BOTTOM, "gold");
        for (int i = 0; i < ChestPages.PAGE_SIZE; i++) {
            chest.setItem(i, new ItemStack(Items.DIRT, 64));
        }
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.getInventory().setItem(0, new ItemStack(Items.DIAMOND, 5));
        ChestMenu menu = ChestMenu.server(0, player.getInventory(), chest);

        int hotbarSlot = menu.slots.size() - 9;
        menu.quickMoveStack(player, hotbarSlot);

        helper.assertValueEqual(chest.getItem(54).getCount(), 5, "diamonds moved to page 2");
        helper.assertTrue(player.getInventory().getItem(0).isEmpty(), "hotbar emptied");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void moduleSlotsRefuseOtherItems(GameTestHelper helper) {
        ChestBlockEntity chest = chest(helper, BOTTOM, "iron");
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ChestMenu menu = ChestMenu.server(0, player.getInventory(), chest);

        int firstModuleSlot = menu.pageSlots();
        helper.assertTrue(menu.getSlot(firstModuleSlot).isActive(), "iron chest has one module slot");
        helper.assertFalse(menu.getSlot(firstModuleSlot + 1).isActive(), "second module slot is hidden");
        helper.assertFalse(
                menu.getSlot(firstModuleSlot).mayPlace(new ItemStack(Items.DIAMOND)), "diamond is not a module");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void explosionResistanceComesFromMaterial(GameTestHelper helper) {
        chest(helper, BOTTOM, "obsidian");
        chest(helper, TOP, "leather");
        var level = helper.getLevel();
        var explosion = new Explosion(level, null, 0, 0, 0, 1.0F, false, Explosion.BlockInteraction.KEEP);
        var calculator = new ExplosionDamageCalculator();

        // The calculator is what explosions query: this goes through the NeoForge hook or the Fabric mixin.
        for (var entry : Map.of(BOTTOM, 1200.0F, TOP, 2.5F).entrySet()) {
            BlockPos pos = helper.absolutePos(entry.getKey());
            float resistance = calculator
                    .getBlockExplosionResistance(
                            explosion, level, pos, level.getBlockState(pos), level.getFluidState(pos))
                    .orElseThrow();
            helper.assertValueEqual(resistance, entry.getValue(), "explosion resistance at " + entry.getKey());
        }
        helper.succeed();
    }

    private static ItemStack filter(Player player, Item... items) {
        ItemStack module = new ItemStack(ModItems.FILTER_MODULE);
        Slot slot = new Slot(new SimpleContainer(module), 0, 0, 0);
        for (Item item : items) {
            module.overrideOtherStackedOnMe(new ItemStack(item), slot, ClickAction.SECONDARY, player, SlotAccess.NULL);
        }
        return module;
    }

    @GameTest(template = TEMPLATE)
    public static void sortingModuleSortsWhenOpened(GameTestHelper helper) {
        ChestBlockEntity chest = chest(helper, BOTTOM, "iron");
        chest.modules().setItem(0, new ItemStack(ModItems.SORTING_MODULE));
        chest.setItem(3, new ItemStack(Items.STONE, 40));
        chest.setItem(7, new ItemStack(Items.DIAMOND, 2));
        chest.setItem(50, new ItemStack(Items.STONE, 40));

        chest.startOpen(helper.makeMockPlayer(GameType.SURVIVAL));

        helper.assertTrue(chest.getItem(0).is(Items.DIAMOND), "diamonds first");
        helper.assertValueEqual(chest.getItem(1).getCount(), 64, "full stack of stone");
        helper.assertValueEqual(chest.getItem(2).getCount(), 16, "rest of the stone");
        helper.assertValueEqual(chest.countItem(Items.STONE), 80, "stone kept");
        helper.assertValueEqual(chest.countItem(Items.DIAMOND), 2, "diamonds kept");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void filterModuleListIsToggled(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);

        helper.assertValueEqual(
                FilterModuleItem.filter(filter(player, Items.DIAMOND, Items.STONE))
                        .size(),
                2,
                "items");
        ItemStack emptied = filter(player, Items.DIAMOND, Items.DIAMOND);
        helper.assertTrue(
                ItemStack.isSameItemSameComponents(emptied, new ItemStack(ModItems.FILTER_MODULE)),
                "an emptied filter is like new");
        helper.succeed();
    }

    /** Through the item transfer API of the loader, as pipes do, then with a vanilla hopper. */
    @GameTest(template = TEMPLATE)
    public static void filterModuleLimitsPipesAndHoppers(GameTestHelper helper) {
        ChestBlockEntity chest = chest(helper, BOTTOM, "iron");
        chest.modules().setItem(0, filter(helper.makeMockPlayer(GameType.SURVIVAL), Items.DIAMOND));
        ChestBlockEntity source = chest(helper, BOTTOM.east(), "iron");
        source.setItem(0, new ItemStack(Items.DIRT, 4));
        source.setItem(1, new ItemStack(Items.DIAMOND, 4));
        int moved = ItemTransfer.INSTANCE.move(
                helper.getLevel(),
                helper.absolutePos(BOTTOM.east()),
                Direction.WEST,
                helper.absolutePos(BOTTOM),
                Direction.EAST,
                64);
        helper.assertValueEqual(moved, 4, "items moved");
        helper.assertValueEqual(source.countItem(Items.DIRT), 4, "dirt refused");

        helper.setBlock(TOP, Blocks.HOPPER);
        HopperBlockEntity hopper = helper.getBlockEntity(TOP);
        hopper.setItem(0, new ItemStack(Items.DIRT));
        hopper.setItem(1, new ItemStack(Items.DIAMOND));
        helper.succeedWhen(() -> {
            helper.assertValueEqual(chest.countItem(Items.DIAMOND), 5, "diamonds in chest");
            helper.assertValueEqual(hopper.countItem(Items.DIRT), 1, "dirt left in hopper");
        });
    }

    @GameTest(template = TEMPLATE)
    public static void compactingModuleCraftsReversibleRecipesOnly(GameTestHelper helper) {
        ChestBlockEntity chest = chest(helper, BOTTOM, "iron");
        chest.modules().setItem(0, new ItemStack(ModItems.COMPACTING_MODULE));
        // One block of iron, two ingots and three nuggets, whatever the steps.
        chest.setItem(0, new ItemStack(Items.IRON_INGOT, 10));
        chest.setItem(1, new ItemStack(Items.IRON_NUGGET, 12));
        // A quartz block does not give its quartz back.
        chest.setItem(2, new ItemStack(Items.QUARTZ, 64));
        ItemStack named = new ItemStack(Items.GOLD_INGOT, 9);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Mine"));
        chest.setItem(3, named);

        helper.succeedWhen(() -> {
            helper.assertValueEqual(chest.countItem(Items.IRON_BLOCK), 1, "iron blocks");
            helper.assertValueEqual(chest.countItem(Items.IRON_INGOT), 2, "iron ingots");
            helper.assertValueEqual(chest.countItem(Items.IRON_NUGGET), 3, "iron nuggets");
            helper.assertValueEqual(chest.countItem(Items.QUARTZ), 64, "quartz");
            helper.assertValueEqual(chest.countItem(Items.GOLD_INGOT), 9, "named ingots");
        });
    }

    @GameTest(template = TEMPLATE)
    public static void compactingModuleWorksInAFullChest(GameTestHelper helper) {
        ChestBlockEntity chest = chest(helper, BOTTOM, "iron");
        for (int i = 2; i < chest.getContainerSize(); i++) {
            chest.setItem(i, new ItemStack(Items.DIRT, 64));
        }
        chest.setItem(0, new ItemStack(Items.IRON_INGOT, 64));
        chest.setItem(1, new ItemStack(Items.IRON_INGOT, 8));
        chest.modules().setItem(0, new ItemStack(ModItems.COMPACTING_MODULE));

        helper.succeedWhen(() -> {
            helper.assertValueEqual(chest.countItem(Items.IRON_BLOCK), 8, "iron blocks");
            helper.assertValueEqual(chest.countItem(Items.IRON_INGOT), 0, "iron ingots");
        });
    }

    @GameTest(template = TEMPLATE)
    public static void tooltipShowsWhatTheMaterialGives(GameTestHelper helper) {
        ItemStack stack = new ItemStack(ModItems.CHEST);
        stack.set(ModComponents.MATERIAL, ResourceKey.create(Material.REGISTRY, LogiMod.id("obsidian")));
        // The name, then slots, module slots and blast resistance.
        var context = Item.TooltipContext.of(helper.getLevel().registryAccess());
        helper.assertValueEqual(
                stack.getTooltipLines(context, null, TooltipFlag.NORMAL).size(), 4, "tooltip lines");
        helper.succeed();
    }
}
