package fr.perret.logimod.pipe;

import fr.perret.logimod.LogiMod;
import fr.perret.logimod.chest.ChestBlockEntity;
import fr.perret.logimod.material.Material;
import fr.perret.logimod.registry.ModBlocks;
import fr.perret.logimod.registry.ModComponents;
import fr.perret.logimod.registry.ModItems;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Most tests use a line along x: source inventory at x = 0, pipes from 1 to 5, target inventory at x = 6. */
public final class ItemPipeGameTests {
    private static final String TEMPLATE = LogiMod.MOD_ID + ":empty_wide";
    private static final BlockPos SOURCE = new BlockPos(0, 1, 3);
    private static final BlockPos TARGET = new BlockPos(6, 1, 3);

    private static Container container(GameTestHelper helper, BlockPos pos, Block block) {
        helper.setBlock(pos, block);
        return helper.<BaseContainerBlockEntity>getBlockEntity(pos);
    }

    /** Placed by a player: the connections and the material are those of a real placement. */
    private static void pipe(GameTestHelper helper, BlockPos pos, Item item, String material) {
        ItemStack stack = new ItemStack(item);
        stack.set(ModComponents.MATERIAL, ResourceKey.create(Material.REGISTRY, LogiMod.id(material)));
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        helper.setBlock(pos, Blocks.AIR);
        helper.placeAt(player, stack, pos.below(), Direction.UP);
        helper.assertTrue(helper.getBlockState(pos).is(Block.byItem(item)), "pipe placed");
    }

    private static void line(GameTestHelper helper, String material) {
        for (int x = 1; x <= 5; x++) {
            pipe(helper, new BlockPos(x, 1, 3), ModItems.ITEM_PIPE, material);
        }
    }

    private static Optional<PipeConnection> configure(GameTestHelper helper, BlockPos pos, Direction face) {
        return ModBlocks.ITEM_PIPE.configure(helper.getLevel(), helper.absolutePos(pos), face);
    }

    private static PipeConnection connection(GameTestHelper helper, BlockPos pos, Direction face) {
        var state = helper.getBlockState(pos);
        return state.getValue(((ItemPipeBlock) state.getBlock()).connection(face));
    }

    private static void assertCount(GameTestHelper helper, Container container, Item item, int count, String name) {
        helper.assertValueEqual(container.countItem(item), count, name);
    }

    /** Iron: 8 items every 10 + 5 x 0.2 = 11 ticks, so 64 items leave in 8 transfers, 77 ticks after the first. */
    @GameTest(template = TEMPLATE, timeoutTicks = 85)
    public static void movesAStackAtTheSpeedOfItsMaterial(GameTestHelper helper) {
        Container source = container(helper, SOURCE, Blocks.CHEST);
        Container target = container(helper, TARGET, Blocks.BARREL);
        source.setItem(0, new ItemStack(Items.DIAMOND, 64));
        line(helper, "iron");
        configure(helper, SOURCE.east(), Direction.WEST);

        helper.runAtTickTime(60, () -> helper.assertTrue(source.countItem(Items.DIAMOND) > 0, "not instantaneous"));
        helper.succeedWhen(() -> assertCount(helper, target, Items.DIAMOND, 64, "diamonds in target"));
    }

    @GameTest(template = TEMPLATE)
    public static void movesBetweenOurChests(GameTestHelper helper) {
        helper.setBlock(SOURCE, ModBlocks.CHEST);
        helper.setBlock(TARGET, ModBlocks.CHEST);
        var iron = ResourceKey.create(Material.REGISTRY, LogiMod.id("iron"));
        ChestBlockEntity source = helper.getBlockEntity(SOURCE);
        ChestBlockEntity target = helper.getBlockEntity(TARGET);
        source.setMaterial(iron);
        target.setMaterial(iron);
        source.setItem(53, new ItemStack(Items.DIAMOND, 8));
        line(helper, "iron");
        configure(helper, SOURCE.east(), Direction.WEST);

        helper.succeedWhen(() -> assertCount(helper, target, Items.DIAMOND, 8, "diamonds in target"));
    }

    @GameTest(template = TEMPLATE)
    public static void nothingMovesWithoutAnInput(GameTestHelper helper) {
        Container source = container(helper, SOURCE, Blocks.CHEST);
        container(helper, TARGET, Blocks.CHEST);
        source.setItem(0, new ItemStack(Items.DIAMOND, 64));
        line(helper, "netherite");

        helper.runAfterDelay(40, () -> {
            assertCount(helper, source, Items.DIAMOND, 64, "diamonds in source");
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE)
    public static void breakingAPipeSplitsTheNetworkWithoutLosingItems(GameTestHelper helper) {
        Container source = container(helper, SOURCE, Blocks.CHEST);
        Container target = container(helper, TARGET, Blocks.CHEST);
        source.setItem(0, new ItemStack(Items.DIAMOND, 64));
        line(helper, "iron");
        configure(helper, SOURCE.east(), Direction.WEST);

        BlockPos middle = new BlockPos(3, 1, 3);
        int[] moved = new int[1];
        helper.runAtTickTime(30, () -> {
            helper.getLevel().destroyBlock(helper.absolutePos(middle), true);
            moved[0] = target.countItem(Items.DIAMOND);
            helper.assertTrue(moved[0] > 0 && moved[0] < 64, "broken during the transfer");
            boolean ironPipeDropped = helper.getEntities(EntityType.ITEM, middle, 2.0).stream()
                    .anyMatch(entity -> entity.getItem().is(ModItems.ITEM_PIPE)
                            && LogiMod.id("iron")
                                    .equals(entity.getItem()
                                            .get(ModComponents.MATERIAL)
                                            .location()));
            helper.assertTrue(ironPipeDropped, "iron pipe dropped");
        });
        helper.runAtTickTime(60, () -> {
            assertCount(helper, target, Items.DIAMOND, moved[0], "diamonds in target once split");
            assertCount(helper, source, Items.DIAMOND, 64 - moved[0], "diamonds in source once split");
            pipe(helper, middle, ModItems.ITEM_PIPE, "iron");
        });
        helper.runAtTickTime(95, () -> {
            helper.assertTrue(target.countItem(Items.DIAMOND) > moved[0], "transfer resumes once repaired");
            helper.assertValueEqual(
                    source.countItem(Items.DIAMOND) + target.countItem(Items.DIAMOND), 64, "total diamonds");
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE)
    public static void bridgeCrossesAnotherPipeWithoutMixing(GameTestHelper helper) {
        Container source = container(helper, SOURCE, Blocks.CHEST);
        Container target = container(helper, TARGET, Blocks.CHEST);
        source.setItem(0, new ItemStack(Items.DIAMOND, 8));
        line(helper, "iron");
        BlockPos center = new BlockPos(3, 1, 3);
        pipe(helper, center, ModItems.ITEM_PIPE_BRIDGE, "iron");
        // The crossing line ends in a closer chest, which must stay empty.
        pipe(helper, center.north(), ModItems.ITEM_PIPE, "iron");
        Container crossing = container(helper, center.north(2), Blocks.CHEST);
        pipe(helper, center.south(), ModItems.ITEM_PIPE, "iron");
        configure(helper, SOURCE.east(), Direction.WEST);

        helper.succeedWhen(() -> {
            assertCount(helper, target, Items.DIAMOND, 8, "diamonds across the bridge");
            assertCount(helper, crossing, Items.DIAMOND, 0, "diamonds in the crossing line");
        });
    }

    @GameTest(template = TEMPLATE)
    public static void fullChestOverflowsIntoTheNext(GameTestHelper helper) {
        Container source = container(helper, SOURCE, Blocks.CHEST);
        Container target = container(helper, TARGET, Blocks.CHEST);
        Container nearest = container(helper, new BlockPos(2, 1, 2), Blocks.HOPPER);
        for (int slot = 0; slot < nearest.getContainerSize(); slot++) {
            nearest.setItem(slot, new ItemStack(Items.DIRT, 64));
        }
        source.setItem(0, new ItemStack(Items.DIAMOND, 8));
        line(helper, "iron");
        configure(helper, SOURCE.east(), Direction.WEST);

        helper.succeedWhen(() -> assertCount(helper, target, Items.DIAMOND, 8, "diamonds in target"));
    }

    /** Both halves of a double chest touch the line: its items must reach the target, not the other half. */
    @GameTest(template = TEMPLATE)
    public static void doubleChestDoesNotFeedItself(GameTestHelper helper) {
        doubleChestDoesNotFeedItself(helper, Blocks.CHEST);
    }

    @GameTest(template = TEMPLATE)
    public static void materialDoubleChestDoesNotFeedItself(GameTestHelper helper) {
        doubleChestDoesNotFeedItself(helper, ModBlocks.CHEST);
    }

    private static void doubleChestDoesNotFeedItself(GameTestHelper helper, Block block) {
        BlockPos west = new BlockPos(1, 1, 2);
        BlockPos east = new BlockPos(2, 1, 2);
        var chest = block.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH);
        helper.setBlock(west, chest.setValue(ChestBlock.TYPE, ChestType.LEFT));
        helper.setBlock(east, chest.setValue(ChestBlock.TYPE, ChestType.RIGHT));
        helper.assertValueEqual(
                ChestBlock.getConnectedDirection(helper.getBlockState(west)), Direction.EAST, "double chest layout");
        for (BlockPos half : List.of(west, east)) {
            if (helper.getBlockEntity(half) instanceof ChestBlockEntity ours) {
                ours.setMaterial(ResourceKey.create(Material.REGISTRY, LogiMod.id("iron")));
            }
        }
        Container source = helper.<BaseContainerBlockEntity>getBlockEntity(west);
        source.setItem(0, new ItemStack(Items.DIAMOND, 8));
        Container target = container(helper, TARGET, Blocks.CHEST);
        line(helper, "iron");
        configure(helper, west.south(), Direction.NORTH);

        helper.succeedWhen(() -> assertCount(helper, target, Items.DIAMOND, 8, "diamonds in target"));
    }

    @GameTest(template = TEMPLATE)
    public static void furnaceIsFilledByItsSides(GameTestHelper helper) {
        Container source = container(helper, SOURCE, Blocks.CHEST);
        BlockPos furnacePos = new BlockPos(5, 0, 3);
        Container furnace = container(helper, furnacePos, Blocks.FURNACE);
        source.setItem(0, new ItemStack(Items.RAW_IRON, 8));
        line(helper, "iron");
        configure(helper, SOURCE.east(), Direction.WEST);

        helper.succeedWhen(() -> helper.assertValueEqual(furnace.getItem(0).getCount(), 8, "raw iron to smelt"));
    }

    @GameTest(template = TEMPLATE)
    public static void wrenchCyclesTheClickedFace(GameTestHelper helper) {
        BlockPos first = new BlockPos(1, 1, 3);
        BlockPos second = first.east();
        container(helper, SOURCE, Blocks.CHEST);
        pipe(helper, first, ModItems.ITEM_PIPE, "iron");
        pipe(helper, second, ModItems.ITEM_PIPE, "copper");

        helper.assertValueEqual(connection(helper, first, Direction.WEST), PipeConnection.OUTPUT, "default");
        for (PipeConnection expected :
                new PipeConnection[] {PipeConnection.INPUT, PipeConnection.NONE, PipeConnection.OUTPUT}) {
            configure(helper, first, Direction.WEST);
            helper.assertValueEqual(connection(helper, first, Direction.WEST), expected, "after a click");
        }

        configure(helper, first, Direction.EAST);
        helper.assertValueEqual(connection(helper, first, Direction.EAST), PipeConnection.NONE, "disabled side");
        helper.assertValueEqual(connection(helper, second, Direction.WEST), PipeConnection.NONE, "other side");
        configure(helper, second, Direction.WEST);
        helper.assertValueEqual(connection(helper, first, Direction.EAST), PipeConnection.PIPE, "enabled again");
        helper.assertTrue(configure(helper, first, Direction.UP).isEmpty(), "nothing to connect above");

        // The side of an arm designates the arm; the core designates the clicked side.
        Vec3 center = Vec3.atCenterOf(first);
        var arm = new BlockHitResult(center.add(-0.4, 0.1875, 0), Direction.UP, first, false);
        var core = new BlockHitResult(center.add(0.1, 0.1875, 0), Direction.UP, first, false);
        helper.assertValueEqual(ItemPipeBlock.clickedFace(arm), Direction.WEST, "clicked arm");
        helper.assertValueEqual(ItemPipeBlock.clickedFace(core), Direction.UP, "clicked core");
        helper.succeed();
    }

    /** Routes to an output 1000 blocks away, where no chunk is loaded. */
    @GameTest(template = TEMPLATE)
    public static void nothingIsSentToAnUnloadedChunk(GameTestHelper helper) {
        Container source = container(helper, SOURCE, Blocks.CHEST);
        source.setItem(0, new ItemStack(Items.DIAMOND, 64));
        pipe(helper, SOURCE.east(), ModItems.ITEM_PIPE, "netherite");
        configure(helper, SOURCE.east(), Direction.WEST);

        var level = helper.getLevel();
        PipeGraph graph = ItemPipeBlockEntity.graph(level);
        BlockPos start = helper.absolutePos(SOURCE.east());
        int up = 1 << Direction.UP.ordinal();
        int down = 1 << Direction.DOWN.ordinal();
        int eastWest = 1 << Direction.EAST.ordinal() | 1 << Direction.WEST.ordinal();
        PipeSpeed speed = PipeSpeed.DEFAULT;
        // Above the other tests, so that no real pipe connects to these.
        BlockPos above = start.above(50);
        for (int y = 0; y < 50; y++) {
            graph.put(start.above(y).asLong(), new PipeGraph.Pipe(up | down, 0, false, speed));
        }
        for (int x = 0; x <= 1000; x++) {
            int outputs = x == 1000 ? up : 0;
            graph.put(above.east(x).asLong(), new PipeGraph.Pipe(eastWest | down, outputs, false, speed));
        }
        BlockPos target = above.east(1000).above();
        helper.assertValueEqual(graph.routes(start.asLong()).size(), 1, "routes");
        helper.assertFalse(level.isLoaded(target), "target chunk loaded before the test");

        helper.runAfterDelay(40, () -> {
            assertCount(helper, source, Items.DIAMOND, 64, "diamonds in source");
            helper.assertFalse(level.isLoaded(target), "target chunk loaded by the pipe");
            helper.succeed();
        });
    }
}
