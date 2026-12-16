package fr.perret.logimod.chest;

import fr.perret.logimod.LogiMod;
import fr.perret.logimod.material.Material;
import fr.perret.logimod.registry.ModBlocks;
import fr.perret.logimod.registry.ModComponents;
import fr.perret.logimod.registry.ModItems;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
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
}
