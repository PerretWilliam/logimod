package fr.perret.logimod.central;

import fr.perret.logimod.LogiMod;
import fr.perret.logimod.chest.ChestBlock;
import fr.perret.logimod.chest.ChestBlockEntity;
import fr.perret.logimod.furnace.FurnaceBlockEntity;
import fr.perret.logimod.material.Material;
import fr.perret.logimod.network.CentralActionPayload.Action;
import fr.perret.logimod.network.CentralUpdatePayload;
import fr.perret.logimod.registry.ModBlocks;
import fr.perret.logimod.registry.ModComponents;
import fr.perret.logimod.registry.ModItems;
import io.netty.buffer.Unpooled;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.BlockHitResult;

/** A terminal at x = 0 and pipes along x from 1 to 5, with the inventories on their sides. */
public final class CentralGameTests {
    private static final String TEMPLATE = LogiMod.MOD_ID + ":empty_wide";
    private static final BlockPos CENTRAL = new BlockPos(0, 1, 3);

    private static ResourceKey<Material> material(String name) {
        return ResourceKey.create(Material.REGISTRY, LogiMod.id(name));
    }

    private static ChestBlockEntity chest(GameTestHelper helper, int x, int z, String material) {
        BlockPos pos = new BlockPos(x, 1, z);
        helper.setBlock(pos, ModBlocks.CHEST);
        ChestBlockEntity chest = helper.getBlockEntity(pos);
        chest.setMaterial(material(material));
        return chest;
    }

    /** A terminal and its client, which only knows what the server sends. */
    private static final class Terminal {
        private final GameTestHelper helper;
        private final Player player;
        private final CentralMenu server;
        private final CentralMenu client;

        /** Places the terminal, then the pipes, which connect to everything already there. */
        Terminal(GameTestHelper helper, String material) {
            this.helper = helper;
            helper.setBlock(CENTRAL, ModBlocks.CENTRAL);
            CentralBlockEntity central = helper.getBlockEntity(CENTRAL);
            central.setMaterial(material(material));
            player = helper.makeMockPlayer(GameType.SURVIVAL);
            ItemStack pipes = new ItemStack(ModItems.ITEM_PIPE, 5);
            pipes.set(ModComponents.MATERIAL, material("iron"));
            player.setItemInHand(InteractionHand.MAIN_HAND, pipes);
            for (int x = 1; x <= 5; x++) {
                helper.placeAt(player, pipes, new BlockPos(x, 0, 3), Direction.UP);
            }
            player.getInventory().clearContent();
            server = CentralMenu.server(1, player.getInventory(), central);
            client = CentralMenu.client(
                    1, helper.makeMockPlayer(GameType.SURVIVAL).getInventory());
            sync();
        }

        /** Through the network format. Returns the number of items that were sent. */
        int sync() {
            int changes = 0;
            for (CentralUpdatePayload payload : server.update()) {
                var buffer = new RegistryFriendlyByteBuf(
                        Unpooled.buffer(), helper.getLevel().registryAccess());
                CentralUpdatePayload.STREAM_CODEC.encode(buffer, payload);
                client.receive(CentralUpdatePayload.STREAM_CODEC.decode(buffer));
                changes += payload.changes().size();
            }
            return changes;
        }

        void act(Action action, Item item) {
            server.act(player, action, item == null ? -1 : id(item));
            sync();
        }

        void insert(ItemStack stack) {
            server.setCarried(stack);
            act(Action.INSERT, null);
        }

        int id(Item item) {
            return client.entries().stream()
                    .filter(entry -> entry.stack.is(item))
                    .findFirst()
                    .map(entry -> entry.id)
                    .orElse(-1);
        }

        void assertCount(Item item, long count) {
            long shown = client.entries().stream()
                    .filter(entry -> entry.stack.is(item))
                    .mapToLong(CentralMenu.Entry::count)
                    .sum();
            helper.assertValueEqual(shown, count, item + " shown");
        }

        int sources() {
            return client.inventories().sources().size();
        }
    }

    @GameTest(template = TEMPLATE)
    public static void takesItemsFromEveryInventory(GameTestHelper helper) {
        ChestBlockEntity first = chest(helper, 1, 2, "iron");
        ChestBlockEntity second = chest(helper, 5, 4, "gold");
        first.setItem(0, new ItemStack(Items.DIAMOND, 40));
        second.setItem(3, new ItemStack(Items.DIAMOND, 50));
        second.setItem(4, new ItemStack(Items.STICK, 5));
        Terminal terminal = new Terminal(helper, "iron");

        terminal.assertCount(Items.DIAMOND, 90);
        terminal.act(Action.TAKE, Items.DIAMOND);
        helper.assertValueEqual(terminal.server.getCarried().getCount(), 64, "a full stack from both chests");
        terminal.assertCount(Items.DIAMOND, 26);
        terminal.act(Action.TAKE, Items.STICK);
        helper.assertTrue(terminal.server.getCarried().is(Items.DIAMOND), "a full cursor takes nothing");
        terminal.server.setCarried(ItemStack.EMPTY);
        terminal.act(Action.TAKE_HALF, Items.STICK);
        helper.assertValueEqual(terminal.server.getCarried().getCount(), 3, "half, rounded up");
        terminal.act(Action.TAKE_TO_INVENTORY, Items.DIAMOND);
        helper.assertValueEqual(terminal.player.getInventory().countItem(Items.DIAMOND), 26, "to the inventory");
        terminal.assertCount(Items.DIAMOND, 0);
        helper.assertValueEqual(first.countItem(Items.DIAMOND) + second.countItem(Items.DIAMOND), 0, "none left");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void aFullInventoryTakesNothing(GameTestHelper helper) {
        ChestBlockEntity chest = chest(helper, 1, 2, "iron");
        chest.setItem(0, new ItemStack(Items.DIAMOND, 40));
        Terminal terminal = new Terminal(helper, "iron");
        for (int slot = 0; slot < 36; slot++) {
            terminal.player.getInventory().setItem(slot, new ItemStack(Items.DIRT, 64));
        }
        terminal.player.getInventory().setItem(5, new ItemStack(Items.DIAMOND, 60));
        terminal.act(Action.TAKE_TO_INVENTORY, Items.DIAMOND);
        helper.assertValueEqual(terminal.player.getInventory().countItem(Items.DIAMOND), 64, "only what fits");
        terminal.act(Action.TAKE_TO_INVENTORY, Items.DIAMOND);
        helper.assertValueEqual(chest.countItem(Items.DIAMOND), 36, "the rest stays");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void putsItemsWithTheirKind(GameTestHelper helper) {
        ChestBlockEntity near = chest(helper, 1, 2, "iron");
        ChestBlockEntity far = chest(helper, 5, 2, "iron");
        far.setItem(0, new ItemStack(Items.DIAMOND));
        ChestBlockEntity filtered = chest(helper, 3, 2, "iron");
        ItemStack filter = new ItemStack(ModItems.FILTER_MODULE);
        filter.set(
                ModComponents.FILTER,
                List.of(BuiltInRegistries.ITEM.getResourceKey(Items.STICK).orElseThrow()));
        filtered.modules().setItem(0, filter);
        Terminal terminal = new Terminal(helper, "iron");

        terminal.insert(new ItemStack(Items.DIAMOND, 10));
        helper.assertTrue(terminal.server.getCarried().isEmpty(), "cursor emptied");
        helper.assertValueEqual(far.countItem(Items.DIAMOND), 11, "next to the other diamonds");
        terminal.insert(new ItemStack(Items.DIRT, 10));
        helper.assertValueEqual(near.countItem(Items.DIRT), 10, "nearest chest");

        // Shift-click from the player, with one chest selected.
        terminal.server.act(terminal.player, Action.SELECT, 1);
        terminal.sync();
        terminal.player.getInventory().setItem(9, new ItemStack(Items.DIRT, 5));
        terminal.player.getInventory().setItem(10, new ItemStack(Items.STICK, 5));
        terminal.server.quickMoveStack(terminal.player, Material.MAX_MODULE_SLOTS);
        terminal.server.quickMoveStack(terminal.player, Material.MAX_MODULE_SLOTS + 1);
        terminal.sync();
        helper.assertValueEqual(terminal.player.getInventory().countItem(Items.DIRT), 5, "refused by the filter");
        helper.assertValueEqual(filtered.countItem(Items.STICK), 5, "accepted by the filter");
        terminal.assertCount(Items.STICK, 5);
        terminal.assertCount(Items.DIAMOND, 0);
        terminal.server.act(terminal.player, Action.SELECT, -1);
        terminal.sync();
        terminal.assertCount(Items.DIAMOND, 11);
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void limitKeepsTheNearestInventories(GameTestHelper helper) {
        for (int x = 1; x <= 5; x++) {
            chest(helper, x, 2, "iron").setItem(0, new ItemStack(Items.DIAMOND, x == 5 ? 10 : 1));
        }
        Terminal terminal = new Terminal(helper, "copper");
        helper.assertValueEqual(terminal.sources(), 4, "limit of copper");
        helper.assertTrue(terminal.client.inventories().full(), "limit reached");
        terminal.assertCount(Items.DIAMOND, 4);
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void aDoubleChestCountsOnce(GameTestHelper helper) {
        ChestBlockEntity right = chest(helper, 3, 2, "iron");
        ChestBlockEntity left = chest(helper, 2, 2, "iron");
        var state = ModBlocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH);
        helper.setBlock(new BlockPos(3, 1, 2), state.setValue(ChestBlock.TYPE, ChestType.RIGHT));
        helper.setBlock(new BlockPos(2, 1, 2), state.setValue(ChestBlock.TYPE, ChestType.LEFT));
        helper.assertTrue(left.partner() == right, "double chest");
        left.setItem(0, new ItemStack(Items.DIAMOND, 7));
        Terminal terminal = new Terminal(helper, "iron");
        helper.assertValueEqual(terminal.sources(), 1, "one inventory");
        terminal.assertCount(Items.DIAMOND, 7);
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void linkedChestsCountOnce(GameTestHelper helper) {
        chest(helper, 2, 2, "iron").setItem(0, new ItemStack(Items.DIAMOND, 7));
        ChestBlockEntity other = chest(helper, 4, 2, "iron");
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack tool = new ItemStack(ModItems.LINKING_TOOL);
        player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        for (int x : new int[] {2, 4}) {
            BlockPos pos = helper.absolutePos(new BlockPos(x, 1, 2));
            tool.useOn(new UseOnContext(
                    player, InteractionHand.MAIN_HAND, new BlockHitResult(pos.getCenter(), Direction.UP, pos, false)));
        }
        helper.assertTrue(other.isLinked(), "linked");
        Terminal terminal = new Terminal(helper, "iron");
        helper.assertValueEqual(terminal.sources(), 1, "one inventory");
        terminal.assertCount(Items.DIAMOND, 7);
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void onlySendsWhatChanged(GameTestHelper helper) {
        ChestBlockEntity chest = chest(helper, 1, 2, "netherite");
        // Over the size of one packet, and as many different components.
        for (int slot = 0; slot < 160; slot++) {
            ItemStack named = new ItemStack(Items.PAPER);
            named.set(DataComponents.CUSTOM_NAME, Component.literal("Paper " + slot));
            chest.setItem(slot, named);
        }
        ChestBlockEntity other = chest(helper, 2, 2, "netherite");
        for (int slot = 0; slot < 160; slot++) {
            ItemStack named = new ItemStack(Items.BOOK);
            named.set(DataComponents.CUSTOM_NAME, Component.literal("Book " + slot));
            other.setItem(slot, named);
        }
        Terminal terminal = new Terminal(helper, "iron");
        helper.assertValueEqual(terminal.client.entries().size(), 320, "entries");
        helper.assertValueEqual(terminal.sync(), 0, "nothing changed");
        chest.getItem(0).grow(1);
        chest.setItem(1, ItemStack.EMPTY);
        chest.setItem(2, new ItemStack(Items.DIAMOND));
        helper.assertValueEqual(terminal.sync(), 4, "more, gone twice, new");
        helper.assertValueEqual(terminal.client.entries().size(), 319, "entries after the change");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void furnacesAreShownByTheModuleOnly(GameTestHelper helper) {
        helper.setBlock(new BlockPos(2, 1, 2), ModBlocks.FURNACE);
        FurnaceBlockEntity furnace = helper.getBlockEntity(new BlockPos(2, 1, 2));
        furnace.setMaterial(material("iron"));
        furnace.setItem(0, new ItemStack(Items.RAW_IRON, 8));
        furnace.setItem(1, new ItemStack(Items.COAL, 8));
        helper.setBlock(new BlockPos(3, 1, 2), Blocks.FURNACE);
        helper.<AbstractFurnaceBlockEntity>getBlockEntity(new BlockPos(3, 1, 2))
                .setItem(0, new ItemStack(Items.RAW_IRON, 8));
        Terminal terminal = new Terminal(helper, "iron");
        helper.assertValueEqual(terminal.sources(), 0, "furnaces are not storage");
        terminal.assertCount(Items.RAW_IRON, 0);
        helper.assertTrue(terminal.client.furnaces().isEmpty(), "nothing without the module");

        terminal.player.getInventory().setItem(9, new ItemStack(ModItems.FURNACE_MONITOR_MODULE, 2));
        terminal.server.quickMoveStack(terminal.player, Material.MAX_MODULE_SLOTS);
        helper.assertValueEqual(
                terminal.player.getInventory().countItem(ModItems.FURNACE_MONITOR_MODULE), 1, "one module placed");
        helper.runAfterDelay(20, () -> {
            terminal.sync();
            helper.assertValueEqual(terminal.client.furnaces().size(), 1, "our furnace");
            var shown = terminal.client.furnaces().getFirst();
            helper.assertTrue(shown.input().is(Items.RAW_IRON), "input");
            helper.assertTrue(shown.progress() > 0 && shown.burn() > 0, "cooking");
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE)
    public static void followsThePipes(GameTestHelper helper) {
        chest(helper, 1, 2, "iron").setItem(0, new ItemStack(Items.DIAMOND));
        chest(helper, 5, 2, "iron").setItem(0, new ItemStack(Items.DIAMOND, 10));
        Terminal terminal = new Terminal(helper, "iron");
        terminal.assertCount(Items.DIAMOND, 11);
        var level = helper.getLevel();
        // A chest that a pipe takes items from is still part of the network.
        ModBlocks.ITEM_PIPE.configure(level, helper.absolutePos(new BlockPos(1, 1, 3)), Direction.NORTH);
        terminal.sync();
        terminal.assertCount(Items.DIAMOND, 11);
        helper.setBlock(new BlockPos(3, 1, 3), Blocks.AIR);
        terminal.sync();
        terminal.assertCount(Items.DIAMOND, 1);
        ModBlocks.ITEM_PIPE.configure(level, helper.absolutePos(new BlockPos(1, 1, 3)), Direction.WEST);
        terminal.sync();
        helper.assertValueEqual(terminal.sources(), 0, "cut with the wrench");
        ModBlocks.ITEM_PIPE.configure(level, helper.absolutePos(new BlockPos(1, 1, 3)), Direction.WEST);
        terminal.sync();
        helper.assertValueEqual(terminal.sources(), 1, "connected again");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void breakingItDropsItsModules(GameTestHelper helper) {
        helper.setBlock(CENTRAL, ModBlocks.CENTRAL);
        CentralBlockEntity central = helper.getBlockEntity(CENTRAL);
        central.setMaterial(material("gold"));
        central.modules().setItem(0, new ItemStack(ModItems.FURNACE_MONITOR_MODULE));
        helper.getLevel().destroyBlock(helper.absolutePos(CENTRAL), true);
        helper.assertItemEntityPresent(ModItems.FURNACE_MONITOR_MODULE, CENTRAL, 2.0);
        helper.assertItemEntityPresent(ModItems.CENTRAL, CENTRAL, 2.0);
        helper.succeed();
    }
}
