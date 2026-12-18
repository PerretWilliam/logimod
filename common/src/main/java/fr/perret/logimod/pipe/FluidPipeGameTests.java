package fr.perret.logimod.pipe;

import fr.perret.logimod.LogiMod;
import fr.perret.logimod.furnace.FurnaceBlockEntity;
import fr.perret.logimod.material.Material;
import fr.perret.logimod.platform.FluidTransfer;
import fr.perret.logimod.registry.ModBlocks;
import fr.perret.logimod.registry.ModComponents;
import fr.perret.logimod.registry.ModItems;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

/** Same layout as {@link ItemPipeGameTests}: source at x = 0, pipes from 1 to 5, target at x = 6. */
public final class FluidPipeGameTests {
    private static final String TEMPLATE = LogiMod.MOD_ID + ":empty_wide";
    private static final BlockPos SOURCE = new BlockPos(0, 1, 3);
    private static final BlockPos FIRST = SOURCE.east();
    private static final BlockPos LAST = new BlockPos(5, 1, 3);
    private static final BlockPos TARGET = new BlockPos(6, 1, 3);

    private static ResourceKey<Material> material(String name) {
        return ResourceKey.create(Material.REGISTRY, LogiMod.id(name));
    }

    private static void pipe(GameTestHelper helper, BlockPos pos) {
        ItemStack stack = new ItemStack(ModItems.FLUID_PIPE);
        stack.set(ModComponents.MATERIAL, material("netherite"));
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        helper.setBlock(pos, Blocks.AIR);
        helper.placeAt(player, stack, pos.below(), Direction.UP);
        helper.assertBlockPresent(ModBlocks.FLUID_PIPE, pos);
    }

    private static void line(GameTestHelper helper) {
        for (int x = 1; x <= 5; x++) {
            pipe(helper, new BlockPos(x, 1, 3));
        }
    }

    private static Optional<PipeConnection> configure(GameTestHelper helper, BlockPos pos, Direction face) {
        return ModBlocks.FLUID_PIPE.configure(helper.getLevel(), helper.absolutePos(pos), face);
    }

    private static void waterCauldron(GameTestHelper helper, BlockPos pos, int level) {
        helper.setBlock(pos, Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, level));
    }

    private static boolean isClogged(GameTestHelper helper, BlockPos pos) {
        return helper.getBlockState(pos).getValue(FluidPipeBlock.CLOGGED);
    }

    private static FurnaceBlockEntity furnace(GameTestHelper helper, BlockPos pos, boolean lavaModule) {
        helper.setBlock(pos, ModBlocks.FURNACE);
        FurnaceBlockEntity furnace = helper.getBlockEntity(pos);
        furnace.setMaterial(material("netherite"));
        if (lavaModule) {
            ItemStack module = new ItemStack(ModItems.LAVA_MODULE);
            module.set(ModComponents.MATERIAL, material("copper"));
            furnace.modules().setItem(0, module);
        }
        return furnace;
    }

    @GameTest(template = TEMPLATE)
    public static void movesLavaBetweenCauldrons(GameTestHelper helper) {
        helper.setBlock(SOURCE, Blocks.LAVA_CAULDRON);
        helper.setBlock(TARGET, Blocks.CAULDRON);
        line(helper);
        helper.assertValueEqual(
                configure(helper, FIRST, Direction.WEST).orElseThrow(), PipeConnection.INPUT, "connection");

        helper.succeedWhen(() -> {
            helper.assertBlockPresent(Blocks.CAULDRON, SOURCE);
            helper.assertBlockPresent(Blocks.LAVA_CAULDRON, TARGET);
        });
    }

    /** A third of a bucket is not a whole number of mB: the cauldron keeps it, on both loaders. */
    @GameTest(template = TEMPLATE)
    public static void leavesAPartlyFilledCauldron(GameTestHelper helper) {
        waterCauldron(helper, SOURCE, 1);
        helper.setBlock(TARGET, Blocks.CAULDRON);
        line(helper);
        configure(helper, FIRST, Direction.WEST);

        helper.runAfterDelay(50, () -> {
            helper.assertBlockPresent(Blocks.WATER_CAULDRON, SOURCE);
            helper.assertBlockPresent(Blocks.CAULDRON, TARGET);
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE)
    public static void lavaModuleFeedsAFurnace(GameTestHelper helper) {
        helper.setBlock(SOURCE, Blocks.LAVA_CAULDRON);
        FurnaceBlockEntity furnace = furnace(helper, TARGET, true);
        furnace.setItem(0, new ItemStack(Items.SAND));
        line(helper);
        configure(helper, FIRST, Direction.WEST);

        helper.succeedWhen(() -> {
            helper.assertTrue(furnace.getItem(2).is(Items.GLASS), "sand cooked without any fuel item");
            helper.assertValueEqual(furnace.lava(), 950, "lava left");
        });
    }

    @GameTest(template = TEMPLATE)
    public static void furnaceWithoutModuleTakesNoLava(GameTestHelper helper) {
        FurnaceBlockEntity furnace = furnace(helper, TARGET, false);
        FurnaceBlockEntity withModule = furnace(helper, SOURCE, true);
        var level = helper.getLevel();
        var fluids = FluidTransfer.INSTANCE;

        helper.assertValueEqual(
                fluids.insert(level, helper.absolutePos(TARGET), Direction.UP, Fluids.LAVA, 1000), 0, "no module");
        BlockPos pos = helper.absolutePos(SOURCE);
        helper.assertValueEqual(fluids.insert(level, pos, Direction.UP, Fluids.WATER, 1000), 0, "water");
        helper.assertValueEqual(fluids.insert(level, pos, Direction.UP, Fluids.LAVA, 5000), 2000, "up to capacity");
        helper.assertValueEqual(fluids.extract(level, pos, Direction.UP, Fluids.LAVA, 1000), 0, "nothing back");
        helper.assertValueEqual(withModule.lava(), 2000, "lava stored");
        helper.assertValueEqual(furnace.lava(), 0, "no lava stored");
        helper.succeed();
    }

    /** Two inputs, one of lava and one of water: the second to arrive clogs its pipe and stops the network. */
    @GameTest(template = TEMPLATE)
    public static void waterAndLavaClogTheNetwork(GameTestHelper helper) {
        BlockPos water = SOURCE.east(2).north();
        helper.setBlock(SOURCE, Blocks.LAVA_CAULDRON);
        waterCauldron(helper, water, 3);
        line(helper);
        configure(helper, FIRST, Direction.WEST);
        configure(helper, water.south(), Direction.NORTH);

        helper.runAfterDelay(30, () -> {
            boolean first = isClogged(helper, FIRST);
            boolean second = isClogged(helper, water.south());
            helper.assertTrue(first != second, "one of the inputs is clogged");
            // A new output receives nothing until the clogged pipe is replaced.
            helper.setBlock(TARGET, Blocks.CAULDRON);
            helper.runAfterDelay(30, () -> {
                helper.assertBlockPresent(Blocks.CAULDRON, TARGET);
                BlockPos clogged = first ? FIRST : water.south();
                helper.setBlock(first ? SOURCE : water, Blocks.AIR);
                pipe(helper, clogged);
                helper.succeedWhen(() -> helper.assertTrue(
                        !helper.getBlockState(TARGET).is(Blocks.CAULDRON), "the cleaned network works again"));
            });
        });
    }

    @GameTest(template = TEMPLATE)
    public static void spillsOneBlockPerBucket(GameTestHelper helper) {
        helper.setBlock(SOURCE, Blocks.LAVA_CAULDRON);
        line(helper);
        configure(helper, FIRST, Direction.WEST);
        helper.assertValueEqual(
                configure(helper, LAST, Direction.UP).orElseThrow(), PipeConnection.OUTPUT, "open to the world");

        helper.runAfterDelay(30, () -> {
            helper.assertBlockPresent(Blocks.CAULDRON, SOURCE);
            helper.assertTrue(
                    helper.getLevel()
                            .getFluidState(helper.absolutePos(LAST.above()))
                            .isSourceOfType(Fluids.LAVA),
                    "lava source above the last pipe");
            // Taken away, it does not come back: the bucket is spent.
            helper.setBlock(LAST.above(), Blocks.AIR);
            helper.runAfterDelay(30, () -> {
                helper.assertFalse(
                        helper.getLevel()
                                .getFluidState(helper.absolutePos(LAST.above()))
                                .isSource(),
                        "no free lava");
                helper.succeed();
            });
        });
    }

    @GameTest(template = TEMPLATE)
    public static void blockedOutputKeepsTheFluid(GameTestHelper helper) {
        helper.setBlock(SOURCE, Blocks.LAVA_CAULDRON);
        helper.setBlock(LAST.above(), Blocks.STONE);
        line(helper);
        configure(helper, LAST, Direction.UP);
        configure(helper, FIRST, Direction.WEST);

        helper.runAfterDelay(25, () -> {
            FluidPipeBlockEntity pipe = helper.getBlockEntity(FIRST);
            helper.assertValueEqual(pipe.amount(), 1000, "lava kept in the pipe");
            helper.assertBlockPresent(Blocks.STONE, LAST.above());
            helper.setBlock(LAST.above(), Blocks.AIR);
            helper.succeedWhen(() -> helper.assertBlockPresent(Blocks.LAVA, LAST.above()));
        });
    }

    @GameTest(template = TEMPLATE)
    public static void neverPumpsTheWorld(GameTestHelper helper) {
        helper.setBlock(TARGET, Blocks.CAULDRON);
        line(helper);
        helper.setBlock(FIRST.above(), Blocks.WATER);

        for (int click = 0; click < 4; click++) {
            helper.assertTrue(
                    configure(helper, FIRST, Direction.UP).orElseThrow() != PipeConnection.INPUT, "not an input");
        }
        helper.runAfterDelay(30, () -> {
            helper.assertBlockPresent(Blocks.CAULDRON, TARGET);
            helper.succeed();
        });
    }

    private static boolean shows(GameTestHelper helper, int x, Fluid fluid) {
        return helper.<FluidPipeBlockEntity>getBlockEntity(new BlockPos(x, 1, 3))
                        .shown()
                == fluid;
    }

    /** With nowhere to go, the lava fills the network; the part cut from the input empties. */
    @GameTest(template = TEMPLATE)
    public static void pipesShowTheFluidOfTheirNetwork(GameTestHelper helper) {
        helper.setBlock(SOURCE, Blocks.LAVA_CAULDRON);
        line(helper);
        helper.assertTrue(shows(helper, 1, Fluids.EMPTY), "empty at first");
        configure(helper, FIRST, Direction.WEST);

        helper.runAfterDelay(25, () -> {
            for (int x = 1; x <= 5; x++) {
                helper.assertTrue(shows(helper, x, Fluids.LAVA), "lava in pipe " + x);
            }
            helper.setBlock(new BlockPos(3, 1, 3), Blocks.AIR);
            helper.runAfterDelay(25, () -> {
                helper.assertTrue(shows(helper, 2, Fluids.LAVA), "lava next to the input");
                helper.assertTrue(shows(helper, 4, Fluids.EMPTY), "nothing past the cut");
                helper.succeed();
            });
        });
    }
}
