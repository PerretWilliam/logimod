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
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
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
import net.minecraft.world.item.context.DirectionalPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.BlockHitResult;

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
    public static void menuShowsTheRowsScrolledTo(GameTestHelper helper) {
        ChestBlockEntity chest = chest(helper, BOTTOM, "gold");
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ChestMenu menu = ChestMenu.server(0, player.getInventory(), chest);

        helper.assertTrue(menu.scrolls(), "nine rows need a scroll bar");
        menu.clickMenuButton(player, 2);
        menu.getSlot(0).set(new ItemStack(Items.DIAMOND));
        helper.assertTrue(chest.getItem(18).is(Items.DIAMOND), "first visible slot of row 2 is inventory slot 18");

        // The row comes from the client: it must stay inside the inventory.
        menu.clickMenuButton(player, 1000);
        helper.assertValueEqual(menu.scroll(), 3, "last position");
        menu.getSlot(53).set(new ItemStack(Items.EMERALD));
        helper.assertTrue(chest.getItem(80).is(Items.EMERALD), "last slot");
        menu.clickMenuButton(player, -5);
        helper.assertValueEqual(menu.scroll(), 0, "first position");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void shiftClickFillsHiddenRows(GameTestHelper helper) {
        ChestBlockEntity chest = chest(helper, BOTTOM, "gold");
        for (int i = 0; i < 54; i++) {
            chest.setItem(i, new ItemStack(Items.DIRT, 64));
        }
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.getInventory().setItem(0, new ItemStack(Items.DIAMOND, 5));
        ChestMenu menu = ChestMenu.server(0, player.getInventory(), chest);

        int hotbarSlot = menu.slots.size() - 9;
        menu.quickMoveStack(player, hotbarSlot);

        helper.assertValueEqual(chest.getItem(54).getCount(), 5, "diamonds moved to the first hidden row");
        helper.assertTrue(player.getInventory().getItem(0).isEmpty(), "hotbar emptied");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void moduleSlotsRefuseOtherItems(GameTestHelper helper) {
        ChestBlockEntity chest = chest(helper, BOTTOM, "iron");
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ChestMenu menu = ChestMenu.server(0, player.getInventory(), chest);

        int firstModuleSlot = menu.visibleSlots();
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

    private static ChestBlockEntity place(GameTestHelper helper, BlockPos pos, String material) {
        return place(helper, pos, material, false);
    }

    /** Placed like a player looking north: the chest faces south. */
    private static ChestBlockEntity place(GameTestHelper helper, BlockPos pos, String material, boolean sneaking) {
        ItemStack stack = new ItemStack(ModItems.CHEST);
        stack.set(ModComponents.MATERIAL, ResourceKey.create(Material.REGISTRY, LogiMod.id(material)));
        ModItems.CHEST.place(
                new DirectionalPlaceContext(
                        helper.getLevel(), helper.absolutePos(pos), Direction.NORTH, stack, Direction.UP) {
                    @Override
                    public boolean isSecondaryUseActive() {
                        return sneaking;
                    }
                });
        return helper.getBlockEntity(pos);
    }

    @GameTest(template = TEMPLATE)
    public static void doubleChestIsOneInventory(GameTestHelper helper) {
        BlockPos east = BOTTOM.east();
        ChestBlockEntity left = place(helper, BOTTOM, "iron");
        left.setItem(3, new ItemStack(Items.DIAMOND));
        ChestBlockEntity right = place(helper, east, "iron");
        ChestBlockEntity gold = place(helper, BOTTOM.west(), "gold");

        helper.assertTrue(left.partner() == right && right.partner() == left, "same materials join");
        helper.assertTrue(gold.partner() == null, "other materials do not join");
        helper.assertValueEqual(gold.getContainerSize(), 81, "gold chest slots");
        helper.assertValueEqual(left.getContainerSize(), 108, "double chest slots");
        helper.assertValueEqual(right.countItem(Items.DIAMOND), 1, "the contents survive joining");
        for (int slot = 0; slot < 108; slot++) {
            left.setItem(slot, new ItemStack(Items.STONE, slot % 64 + 1));
        }
        for (int slot = 0; slot < 108; slot++) {
            helper.assertValueEqual(right.getItem(slot).getCount(), slot % 64 + 1, "slot " + slot);
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void breakingAHalfKeepsTheOther(GameTestHelper helper) {
        ChestBlockEntity left = place(helper, BOTTOM, "iron");
        ChestBlockEntity right = place(helper, BOTTOM.east(), "iron");
        left.getItems().set(5, new ItemStack(Items.DIAMOND, 3));
        right.getItems().set(5, new ItemStack(Items.EMERALD, 4));

        helper.getLevel().destroyBlock(helper.absolutePos(BOTTOM.east()), true);

        helper.assertBlockProperty(BOTTOM, ChestBlock.TYPE, ChestType.SINGLE);
        helper.assertValueEqual(left.getContainerSize(), 54, "slots left");
        helper.assertValueEqual(left.countItem(Items.DIAMOND), 3, "diamonds kept");
        helper.assertItemEntityCountIs(Items.EMERALD, BOTTOM, 3.0, 4);
        helper.assertItemEntityNotPresent(Items.DIAMOND, BOTTOM, 3.0);
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void doubleChestSharesModules(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ChestBlockEntity left = place(helper, BOTTOM, "iron");
        ChestBlockEntity right = place(helper, BOTTOM.east(), "iron");
        left.modules().setItem(0, filter(player, Items.DIAMOND));
        right.modules().setItem(0, new ItemStack(ModItems.SORTING_MODULE));
        left.setItem(107, new ItemStack(Items.DIAMOND, 40));
        left.setItem(60, new ItemStack(Items.DIAMOND, 40));

        helper.assertFalse(
                right.canPlaceItemThroughFace(0, new ItemStack(Items.DIRT), Direction.UP), "filter of the other half");
        ChestMenu menu = ChestMenu.server(0, player.getInventory(), right);
        helper.assertValueEqual(menu.moduleSlots(), 2, "module slots");
        helper.assertValueEqual(left.getItem(0).getCount(), 64, "sorted across both halves");
        helper.assertValueEqual(left.getItem(1).getCount(), 16, "rest of the diamonds");
        helper.assertTrue(menu.isFor(left) && menu.isFor(right), "both lids open");
        helper.assertValueEqual(menu.maxScroll(), 6, "twelve rows");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void menuClosesWhenTheChestGainsOrLosesAHalf(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(helper.absoluteVec(BOTTOM.getCenter()));
        ChestBlockEntity left = place(helper, BOTTOM, "iron");
        ChestMenu single = ChestMenu.server(0, player.getInventory(), left);
        helper.assertTrue(single.stillValid(player), "single chest open");

        place(helper, BOTTOM.east(), "iron");
        helper.assertFalse(single.stillValid(player), "closed by the new half");
        ChestMenu pair = ChestMenu.server(0, player.getInventory(), left);
        helper.assertTrue(pair.stillValid(player), "double chest open");

        helper.setBlock(BOTTOM.east(), Blocks.AIR);
        helper.assertFalse(pair.stillValid(player), "closed by the lost half");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void sneakingKeepsChestsApart(GameTestHelper helper) {
        ChestBlockEntity left = place(helper, BOTTOM, "iron");
        ChestBlockEntity right = place(helper, BOTTOM.east(), "iron", true);

        helper.assertTrue(left.partner() == null && right.partner() == null, "two single chests");
        helper.assertValueEqual(left.getContainerSize(), 54, "slots");
        helper.succeed();
    }

    @GameTest(template = LogiMod.MOD_ID + ":empty_wide")
    public static void doubleChestsFitSideBySide(GameTestHelper helper) {
        ChestBlockEntity[] chests = new ChestBlockEntity[4];
        for (int i = 0; i < 4; i++) {
            chests[i] = place(helper, new BlockPos(1 + i, 1, 3), "iron");
        }

        helper.assertTrue(chests[0].partner() == chests[1] && chests[1].partner() == chests[0], "first pair");
        helper.assertTrue(chests[2].partner() == chests[3] && chests[3].partner() == chests[2], "second pair");
        helper.succeed();
    }

    private static ItemStack use(GameTestHelper helper, ItemStack tool, ChestBlockEntity... chests) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        for (ChestBlockEntity chest : chests) {
            var hit = new BlockHitResult(chest.getBlockPos().getCenter(), Direction.UP, chest.getBlockPos(), false);
            tool.useOn(new UseOnContext(chest.getLevel(), player, InteractionHand.MAIN_HAND, tool, hit) {});
        }
        return tool;
    }

    /** A chest with 5 diamonds and a filter, linked to an empty one. */
    private static ChestBlockEntity[] linkedPair(GameTestHelper helper) {
        ChestBlockEntity first = chest(helper, BOTTOM, "iron");
        ChestBlockEntity second = chest(helper, TOP, "iron");
        first.setItem(53, new ItemStack(Items.DIAMOND, 5));
        first.modules().setItem(0, filter(helper.makeMockPlayer(GameType.SURVIVAL), Items.DIAMOND));
        ItemStack tool = use(helper, new ItemStack(ModItems.LINKING_TOOL, 2), first, second);
        helper.assertTrue(first.isLinked() && second.isLinked(), "linked");
        helper.assertValueEqual(tool.getCount(), 1, "tools left");
        helper.assertFalse(tool.has(ModComponents.LINK_START), "ready for another link");
        return new ChestBlockEntity[] {first, second};
    }

    @GameTest(template = TEMPLATE)
    public static void linkedChestsShareTheirContents(GameTestHelper helper) {
        ChestBlockEntity[] chests = linkedPair(helper);

        helper.assertValueEqual(chests[1].getItem(53).getCount(), 5, "diamonds seen from the second chest");
        helper.assertFalse(
                chests[1].canPlaceItemThroughFace(0, new ItemStack(Items.DIRT), Direction.UP), "shared filter");
        chests[1].removeItem(53, 2);
        helper.assertValueEqual(chests[0].countItem(Items.DIAMOND), 3, "diamonds left in the first chest");
        helper.assertTrue(chests[0].sharesContentsWith(chests[1]), "pipes do not move items between them");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void brokenLinkKeepsThenDropsTheContents(GameTestHelper helper) {
        ChestBlockEntity[] chests = linkedPair(helper);

        helper.getLevel().destroyBlock(helper.absolutePos(BOTTOM), true);
        helper.assertItemEntityNotPresent(Items.DIAMOND, BOTTOM, 3.0);
        helper.assertItemEntityNotPresent(ModItems.FILTER_MODULE, BOTTOM, 3.0);
        helper.assertTrue(chests[0].isEmpty(), "nothing left in the broken chest");
        helper.assertFalse(chests[1].isLinked(), "back to a normal chest");
        helper.assertValueEqual(chests[1].getContainerSize(), 54, "same size");
        helper.assertValueEqual(chests[1].countItem(Items.DIAMOND), 5, "diamonds kept");

        // Linked again, then both broken: one copy of everything.
        ChestBlockEntity third = chest(helper, BOTTOM, "iron");
        use(helper, new ItemStack(ModItems.LINKING_TOOL), chests[1], third);
        helper.assertValueEqual(third.countItem(Items.DIAMOND), 5, "diamonds in the new link");
        helper.getLevel().destroyBlock(helper.absolutePos(TOP), true);
        helper.getLevel().destroyBlock(helper.absolutePos(BOTTOM), true);
        helper.assertItemEntityCountIs(Items.DIAMOND, BOTTOM, 4.0, 5);
        helper.assertItemEntityCountIs(ModItems.FILTER_MODULE, BOTTOM, 4.0, 1);
        boolean plain = helper.getEntities(EntityType.ITEM, BOTTOM, 4.0).stream()
                .map(ItemEntity::getItem)
                .filter(stack -> stack.is(ModItems.CHEST))
                .allMatch(stack -> stack.get(DataComponents.BLOCK_ENTITY_DATA) == null);
        helper.assertTrue(plain, "the chest item does not carry the link");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void linkIsRefusedRatherThanLosingItems(GameTestHelper helper) {
        ChestBlockEntity first = chest(helper, BOTTOM, "iron");
        ChestBlockEntity second = chest(helper, TOP, "iron");
        ChestBlockEntity gold = chest(helper, TOP.above(), "gold");
        first.setItem(0, new ItemStack(Items.DIAMOND));
        second.modules().setItem(0, new ItemStack(ModItems.SORTING_MODULE));

        ItemStack tool = use(helper, new ItemStack(ModItems.LINKING_TOOL), first, second, gold);
        helper.assertFalse(first.isLinked() || second.isLinked() || gold.isLinked(), "nothing linked");
        helper.assertValueEqual(tool.getCount(), 1, "tool kept");
        helper.assertTrue(tool.has(ModComponents.LINK_START), "first chest still chosen");
        use(helper, tool, first);
        helper.assertFalse(tool.has(ModComponents.LINK_START), "same chest again: cancelled");
        use(helper, tool, first);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        player.setShiftKeyDown(true);
        tool.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        helper.assertFalse(tool.has(ModComponents.LINK_START), "cancelled from anywhere");
        helper.assertValueEqual(first.countItem(Items.DIAMOND), 1, "diamond kept");
        helper.assertTrue(second.modules().getItem(0).is(ModItems.SORTING_MODULE), "module kept");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void onlyTheEndsOfALinkHaveItsContents(GameTestHelper helper) {
        ChestBlockEntity[] chests = linkedPair(helper);
        var registries = helper.getLevel().registryAccess();
        var tag = chests[0].saveWithFullMetadata(registries);

        chests[0].loadWithComponents(tag, registries);
        helper.assertValueEqual(chests[0].countItem(Items.DIAMOND), 5, "diamonds after loading");
        helper.assertTrue(chests[0].isLinked(), "still linked");
        ChestBlockEntity copy = chest(helper, BOTTOM.east(), "iron");
        copy.loadWithComponents(tag, registries);
        helper.assertTrue(copy.isEmpty() && !copy.isLinked(), "a copy is empty");

        // What /setblock and /clone do before they replace a block.
        chests[0].clearContent();
        helper.assertValueEqual(chests[1].countItem(Items.DIAMOND), 5, "the other end keeps the contents");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void linksAreSavedWithTheWorld(GameTestHelper helper) {
        ChestBlockEntity[] chests = linkedPair(helper);
        var registries = helper.getLevel().registryAccess();
        var links = ChestLinks.get(helper.getLevel().getServer());
        var id = chests[0].link().id();
        var end = GlobalPos.of(helper.getLevel().dimension(), helper.absolutePos(TOP));

        var loaded = ChestLinks.load(links.save(new CompoundTag(), registries), registries)
                .find(id, end);
        helper.assertTrue(loaded != null && loaded.isPair(), "link loaded");
        helper.assertValueEqual(loaded.items().get(53).getCount(), 5, "diamonds");
        helper.assertTrue(loaded.modules().getItem(0).is(ModItems.FILTER_MODULE), "module");
        helper.succeed();
    }

    /** The nether side unloads once the link is made: the overworld side still works, and the nether one follows. */
    @GameTest(template = TEMPLATE, timeoutTicks = 400)
    public static void linkWorksAcrossDimensionsWithTheOtherEndUnloaded(GameTestHelper helper) {
        ServerLevel nether = helper.getLevel().getServer().getLevel(Level.NETHER);
        // The test area is below the bottom of the nether.
        BlockPos pos = helper.absolutePos(BOTTOM).atY(64);
        nether.setBlockAndUpdate(pos, ModBlocks.CHEST.defaultBlockState());
        ChestBlockEntity far = (ChestBlockEntity) nether.getBlockEntity(pos);
        far.setMaterial(ResourceKey.create(Material.REGISTRY, LogiMod.id("iron")));
        ChestBlockEntity near = chest(helper, BOTTOM, "iron");
        use(helper, new ItemStack(ModItems.LINKING_TOOL), far, near);
        helper.assertTrue(near.isLinked(), "linked");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(far.isRemoved(), "nether chunk unloaded"))
                .thenExecute(() -> {
                    near.setItem(0, new ItemStack(Items.DIAMOND, 7));
                    helper.assertFalse(nether.isLoaded(pos), "the other end stays unloaded");
                    ChestBlockEntity reloaded = (ChestBlockEntity) nether.getBlockEntity(pos);
                    helper.assertTrue(reloaded != far, "loaded from the chunk");
                    helper.assertValueEqual(reloaded.countItem(Items.DIAMOND), 7, "diamonds in the nether");
                    nether.removeBlock(pos, false);
                    helper.assertFalse(near.isLinked(), "link broken");
                    helper.assertValueEqual(near.countItem(Items.DIAMOND), 7, "diamonds kept");
                })
                .thenSucceed();
    }

    @GameTest(template = LogiMod.MOD_ID + ":empty_wide")
    public static void doubleChestsLinkHalfByHalf(GameTestHelper helper) {
        ChestBlockEntity[] chests = new ChestBlockEntity[4];
        for (int i = 0; i < 4; i++) {
            chests[i] = place(helper, new BlockPos(1 + i % 2, 1, 1 + i / 2 * 2), "iron");
        }
        for (int slot = 0; slot < 108; slot++) {
            chests[0].setItem(slot, new ItemStack(Items.STONE, slot % 64 + 1));
        }
        // From the other half of the second chest: the order of the slots does not depend on it.
        use(helper, new ItemStack(ModItems.LINKING_TOOL), chests[0], chests[3]);
        for (int slot = 0; slot < 108; slot++) {
            helper.assertValueEqual(chests[2].getItem(slot).getCount(), slot % 64 + 1, "slot " + slot);
        }
        helper.assertTrue(chests[0].sharesContentsWith(chests[3]), "same contents from any half");
        int total = chests[0].countItem(Items.STONE);

        helper.getLevel().destroyBlock(chests[0].getBlockPos(), true);
        helper.assertItemEntityNotPresent(Items.STONE, BOTTOM, 6.0);
        helper.assertValueEqual(chests[2].countItem(Items.STONE), total, "the whole chest keeps everything");
        helper.assertTrue(chests[1].isLinked(), "the other half is still linked");
        ChestBlockEntity neighbor = place(helper, new BlockPos(1, 1, 1), "iron");
        helper.assertTrue(neighbor.partner() == null, "a linked chest does not join a new one");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void menuClosesWhenTheChestIsLinked(GameTestHelper helper) {
        ChestBlockEntity first = chest(helper, BOTTOM, "iron");
        ChestBlockEntity second = chest(helper, TOP, "iron");
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(helper.absoluteVec(BOTTOM.getCenter()));
        ChestMenu menu = ChestMenu.server(0, player.getInventory(), second);
        helper.assertTrue(menu.stillValid(player), "open");

        use(helper, new ItemStack(ModItems.LINKING_TOOL), first, second);
        helper.assertFalse(menu.stillValid(player), "its slots are no longer those of the chest");
        helper.succeed();
    }

    private static ItemStack upgrade(GameTestHelper helper, String material, int count, ChestBlockEntity chest) {
        ItemStack stack = new ItemStack(ModItems.CHEST_UPGRADE, count);
        stack.set(ModComponents.MATERIAL, ResourceKey.create(Material.REGISTRY, LogiMod.id(material)));
        return use(helper, stack, chest);
    }

    @GameTest(template = TEMPLATE)
    public static void upgradeKeepsTheContents(GameTestHelper helper) {
        ChestBlockEntity chest = chest(helper, BOTTOM, "iron");
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(helper.absoluteVec(BOTTOM.getCenter()));
        chest.setItem(53, new ItemStack(Items.DIAMOND, 5));
        chest.modules().setItem(0, new ItemStack(ModItems.FILTER_MODULE));
        ChestMenu menu = ChestMenu.server(0, player.getInventory(), chest);

        helper.assertValueEqual(upgrade(helper, "diamond", 1, chest).getCount(), 1, "a tier cannot be skipped");
        helper.assertValueEqual(chest.getContainerSize(), 54, "still iron");
        helper.assertTrue(upgrade(helper, "gold", 1, chest).isEmpty(), "upgrade used up");
        helper.assertValueEqual(chest.getContainerSize(), 81, "gold chest slots");
        helper.assertValueEqual(chest.modules().getContainerSize(), 2, "gold chest module slots");
        helper.assertValueEqual(chest.getItem(53).getCount(), 5, "diamonds in their slot");
        helper.assertTrue(chest.modules().getItem(0).is(ModItems.FILTER_MODULE), "module kept");
        helper.assertFalse(menu.stillValid(player), "open menus close");

        var registries = helper.getLevel().registryAccess();
        chest.loadWithComponents(chest.saveWithFullMetadata(registries), registries);
        helper.assertValueEqual(chest.getContainerSize(), 81, "size after loading");
        helper.assertValueEqual(chest.countItem(Items.DIAMOND), 5, "diamonds after loading");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void doubleChestNeedsTwoUpgrades(GameTestHelper helper) {
        ChestBlockEntity left = place(helper, BOTTOM, "iron");
        ChestBlockEntity right = place(helper, BOTTOM.east(), "iron");
        for (int slot = 0; slot < 108; slot++) {
            left.setItem(slot, new ItemStack(Items.STONE, slot % 64 + 1));
        }
        int stones = left.countItem(Items.STONE);

        helper.assertValueEqual(upgrade(helper, "gold", 1, left).getCount(), 1, "one is not enough");
        helper.assertValueEqual(left.getContainerSize(), 108, "still iron");
        helper.assertValueEqual(upgrade(helper, "gold", 3, right).getCount(), 1, "two used up");
        helper.assertTrue(left.partner() == right && right.partner() == left, "still a double chest");
        helper.assertValueEqual(left.getContainerSize(), 162, "double gold chest slots");
        helper.assertValueEqual(right.countItem(Items.STONE), stones, "stones kept");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void linkedChestsAreUpgradedTogether(GameTestHelper helper) {
        ChestBlockEntity[] chests = linkedPair(helper);

        helper.assertValueEqual(upgrade(helper, "gold", 1, chests[0]).getCount(), 1, "one per chest");
        helper.assertTrue(upgrade(helper, "gold", 2, chests[0]).isEmpty(), "two used up");
        for (ChestBlockEntity chest : chests) {
            helper.assertTrue(chest.isLinked(), "still linked");
            helper.assertValueEqual(chest.getContainerSize(), 81, "gold chest slots");
            helper.assertValueEqual(chest.getItem(53).getCount(), 5, "diamonds");
            helper.assertTrue(chest.modules().getItem(0).is(ModItems.FILTER_MODULE), "module");
        }
        chests[0].setItem(80, new ItemStack(Items.DIAMOND));
        helper.assertValueEqual(chests[1].countItem(Items.DIAMOND), 6, "contents still shared");
        helper.succeed();
    }
}
