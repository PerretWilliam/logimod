package fr.perret.logimod.central;

import fr.perret.logimod.crafting.CraftingTableBlockEntity;
import fr.perret.logimod.crafting.RecipePattern;
import fr.perret.logimod.furnace.FurnaceBlockEntity;
import fr.perret.logimod.material.Material;
import fr.perret.logimod.material.MaterialHolder;
import fr.perret.logimod.module.ModuleSlot;
import fr.perret.logimod.network.CentralActionPayload;
import fr.perret.logimod.network.CentralUpdatePayload;
import fr.perret.logimod.registry.ModItems;
import fr.perret.logimod.registry.ModMenus;
import fr.perret.logimod.registry.ModTags;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2LongMap;
import it.unimi.dsi.fastutil.objects.Object2LongOpenCustomHashMap;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.Nameable;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;

/**
 * The items of a {@link CentralNetwork}, the modules of the terminal and the player inventory.
 *
 * <p>The items of the network have no slot: the server counts them twice a second, and after each click of the player,
 * then sends what changed. The client answers with {@link CentralActionPayload}s and never predicts the result.
 */
// ponytail: each open screen counts the items by itself; share the result per terminal if many players use the same
// one.
public class CentralMenu extends AbstractContainerMenu {
    public static final int ROWS = 6;
    public static final int COLUMNS = 9;

    private static final int REFRESH_TICKS = 10;
    /** Keeps every packet far below the size limit, even with large components. */
    private static final int MAX_CHANGES = 256;

    private static final int PLAYER_START = Material.MAX_MODULE_SLOTS;

    /** An item of the network, as the client knows it. */
    public static final class Entry {
        public final int id;
        public final ItemStack stack;
        private long count;

        private Entry(int id, ItemStack stack) {
            this.id = id;
            this.stack = stack;
        }

        /** 0 once none is left: the entry is then no longer in {@link #entries()}. */
        public long count() {
            return count;
        }
    }

    private final Container modules;
    private final ContainerData data;
    private final @Nullable CentralBlockEntity central;

    // Server: what the client knows.
    private final Object2LongMap<ItemStack> counts = new Object2LongOpenCustomHashMap<>(CentralNetwork.SAME_ITEM);
    private final Object2LongMap<ItemStack> ids = new Object2LongOpenCustomHashMap<>(CentralNetwork.SAME_ITEM);
    private final Int2ObjectMap<ItemStack> items = new Int2ObjectOpenHashMap<>();
    private int nextId;
    private long nextRefresh;
    private @Nullable BlockPos selected;

    // Client: what the server sent. The server keeps the last inventories and furnaces it sent here too.
    private final Int2ObjectMap<Entry> entries = new Int2ObjectOpenHashMap<>();
    private CentralUpdatePayload.Inventories inventories =
            new CentralUpdatePayload.Inventories(List.of(), -1, 0, false);
    private List<CentralUpdatePayload.Furnace> furnaces = List.of();
    private List<CentralUpdatePayload.Craft> crafts = List.of();
    private int version;

    private CentralMenu(
            int containerId,
            Inventory inventory,
            Container modules,
            ContainerData data,
            @Nullable CentralBlockEntity central) {
        super(ModMenus.CENTRAL, containerId);
        this.modules = modules;
        this.data = data;
        this.central = central;
        for (int i = 0; i < Material.MAX_MODULE_SLOTS; i++) {
            // A second module of the same kind would do nothing.
            addSlot(new ModuleSlot(
                    modules,
                    i,
                    this::moduleSlots,
                    stack -> stack.is(ModTags.CENTRAL_MODULES) && modules.countItem(stack.getItem()) == 0));
        }
        int inventoryY = 18 + ROWS * 18 + 13;
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(new Slot(inventory, column + row * 9 + 9, 8 + column * 18, inventoryY + row * 18));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlot(new Slot(inventory, column, 8 + column * 18, inventoryY + 58));
        }
        addDataSlots(data);
    }

    public static CentralMenu client(int containerId, Inventory inventory) {
        return new CentralMenu(
                containerId,
                inventory,
                new SimpleContainer(Material.MAX_MODULE_SLOTS),
                new SimpleContainerData(1),
                null);
    }

    public static CentralMenu server(int containerId, Inventory inventory, CentralBlockEntity central) {
        ContainerData data = new ContainerData() {
            @Override
            public int get(int index) {
                return central.moduleSlots();
            }

            @Override
            public void set(int index, int value) {}

            @Override
            public int getCount() {
                return 1;
            }
        };
        return new CentralMenu(containerId, inventory, central.modules(), data, central);
    }

    public int moduleSlots() {
        return data.get(0);
    }

    public boolean hasFurnaceMonitor() {
        return hasModule(ModItems.FURNACE_MONITOR_MODULE);
    }

    public boolean hasAutoCraft() {
        return hasModule(ModItems.AUTO_CRAFT_MODULE);
    }

    private boolean hasModule(Item module) {
        return IntStream.range(0, moduleSlots())
                .anyMatch(slot -> modules.getItem(slot).is(module));
    }

    public Collection<Entry> entries() {
        return entries.values();
    }

    public CentralUpdatePayload.Inventories inventories() {
        return inventories;
    }

    public List<CentralUpdatePayload.Furnace> furnaces() {
        return furnaces;
    }

    /** The recipes of the connected crafting tables. */
    public List<CentralUpdatePayload.Craft> crafts() {
        return crafts;
    }

    /** Changes with {@link #entries()}. */
    public int version() {
        return version;
    }

    public void receive(CentralUpdatePayload update) {
        for (var change : update.changes()) {
            Entry entry = entries.get(change.id());
            if (entry == null) {
                if (change.stack().isEmpty()) {
                    continue;
                }
                entry = new Entry(change.id(), change.stack());
                entries.put(change.id(), entry);
            }
            entry.count = change.count();
            if (change.count() == 0) {
                entries.remove(change.id());
            }
            version++;
        }
        update.inventories().ifPresent(value -> inventories = value);
        update.furnaces().ifPresent(value -> furnaces = value);
        update.crafts().ifPresent(value -> crafts = value);
    }

    private CentralNetwork network() {
        return CentralNetwork.find((ServerLevel) central.getLevel(), central.getBlockPos(), central.limit());
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (central != null
                && slots.get(PLAYER_START).container instanceof Inventory inventory
                && inventory.player instanceof ServerPlayer player
                && player.level().getGameTime() >= nextRefresh) {
            nextRefresh = player.level().getGameTime() + REFRESH_TICKS;
            update().forEach(payload -> player.connection.send(new ClientboundCustomPayloadPacket(payload)));
        }
    }

    /** What changed since the last call. */
    public List<CentralUpdatePayload> update() {
        CentralNetwork network = network();
        var newInventories = describe(network);
        Optional<CentralUpdatePayload.Inventories> inventoriesChange =
                newInventories.equals(inventories) ? Optional.empty() : Optional.of(newInventories);
        inventories = newInventories;

        List<CentralUpdatePayload.Furnace> newFurnaces = hasFurnaceMonitor()
                ? network.furnaces().stream().map(CentralMenu::describe).toList()
                : List.of();
        boolean sameFurnaces = newFurnaces.size() == furnaces.size()
                && IntStream.range(0, newFurnaces.size())
                        .allMatch(i -> newFurnaces.get(i).matches(furnaces.get(i)));
        furnaces = newFurnaces;

        List<CentralUpdatePayload.Craft> newCrafts = hasAutoCraft()
                ? network.tables().stream().flatMap(CentralMenu::describe).toList()
                : List.of();
        boolean sameCrafts = newCrafts.size() == crafts.size()
                && IntStream.range(0, newCrafts.size())
                        .allMatch(i -> newCrafts.get(i).matches(crafts.get(i)));
        crafts = newCrafts;

        List<CentralUpdatePayload.Change> changes = countItems(network);
        List<CentralUpdatePayload> payloads = new ArrayList<>();
        if (!changes.isEmpty() || inventoriesChange.isPresent() || !sameFurnaces || !sameCrafts) {
            payloads.add(new CentralUpdatePayload(
                    containerId,
                    changes.subList(0, Math.min(MAX_CHANGES, changes.size())),
                    inventoriesChange,
                    sameFurnaces ? Optional.empty() : Optional.of(newFurnaces),
                    sameCrafts ? Optional.empty() : Optional.of(newCrafts)));
        }
        for (int from = MAX_CHANGES; from < changes.size(); from += MAX_CHANGES) {
            payloads.add(new CentralUpdatePayload(
                    containerId,
                    changes.subList(from, Math.min(from + MAX_CHANGES, changes.size())),
                    Optional.empty(),
                    Optional.empty(),
                    Optional.empty()));
        }
        return payloads;
    }

    private List<CentralUpdatePayload.Change> countItems(CentralNetwork network) {
        Object2LongMap<ItemStack> current = network.count(selected);
        List<CentralUpdatePayload.Change> changes = new ArrayList<>();
        for (var entry : current.object2LongEntrySet()) {
            ItemStack item = entry.getKey();
            long count = entry.getLongValue();
            if (!ids.containsKey(item)) {
                ids.put(item, nextId);
                items.put(nextId, item);
                changes.add(new CentralUpdatePayload.Change(nextId, item, count));
                nextId++;
            } else if (counts.getLong(item) != count) {
                changes.add(new CentralUpdatePayload.Change((int) ids.getLong(item), ItemStack.EMPTY, count));
            }
        }
        ObjectIterator<Object2LongMap.Entry<ItemStack>> known =
                ids.object2LongEntrySet().iterator();
        while (known.hasNext()) {
            var entry = known.next();
            if (!current.containsKey(entry.getKey())) {
                int id = (int) entry.getLongValue();
                changes.add(new CentralUpdatePayload.Change(id, ItemStack.EMPTY, 0));
                items.remove(id);
                known.remove();
            }
        }
        counts.clear();
        counts.putAll(current);
        return changes;
    }

    private CentralUpdatePayload.Inventories describe(CentralNetwork network) {
        Level level = central.getLevel();
        List<CentralUpdatePayload.Source> sources = network.storages().stream()
                .map(storage -> describe(level, storage.pos()))
                .toList();
        int index = IntStream.range(0, sources.size())
                .filter(i -> sources.get(i).pos().equals(selected))
                .findFirst()
                .orElse(-1);
        if (index < 0) {
            selected = null;
        }
        return new CentralUpdatePayload.Inventories(sources, index, central.limit(), network.isFull());
    }

    private static CentralUpdatePayload.Source describe(Level level, BlockPos pos) {
        BlockEntity blockEntity = level.getBlockEntity(pos);
        var block = level.getBlockState(pos).getBlock();
        return new CentralUpdatePayload.Source(
                blockEntity instanceof Nameable nameable ? nameable.getDisplayName() : block.getName(),
                block.asItem(),
                blockEntity instanceof MaterialHolder holder
                        ? Optional.ofNullable(holder.materialKey())
                        : Optional.empty(),
                pos);
    }

    private static CentralUpdatePayload.Furnace describe(FurnaceBlockEntity furnace) {
        return new CentralUpdatePayload.Furnace(
                describe(furnace.getLevel(), furnace.getBlockPos()),
                furnace.getItem(0).copy(),
                furnace.getItem(1).copy(),
                furnace.getItem(2).copy(),
                furnace.progressPercent(),
                furnace.burnPercent());
    }

    /** The recipes that craft something, with the slot of their module. */
    private static Stream<CentralUpdatePayload.Craft> describe(CraftingTableBlockEntity table) {
        var source = describe(table.getLevel(), table.getBlockPos());
        return IntStream.range(0, Material.MAX_RECIPES)
                .filter(slot -> table.pattern(slot) != null
                        && !table.pattern(slot).result().isEmpty())
                .mapToObj(slot -> {
                    RecipePattern pattern = table.pattern(slot);
                    return new CentralUpdatePayload.Craft(
                            source, slot, pattern.result(), pattern.ingredients(), table.ordered(slot));
                });
    }

    private void order(CentralActionPayload.Action action, int target) {
        if (target < 0
                || target >= crafts.size()
                || !(central.getLevel()
                                .getBlockEntity(crafts.get(target).table().pos())
                        instanceof CraftingTableBlockEntity table)) {
            return;
        }
        var craft = crafts.get(target);
        switch (action) {
            case CANCEL_CRAFT -> table.cancelOrder(craft.slot());
            case CRAFT_STACK ->
                table.order(
                        central.getBlockPos(),
                        craft.slot(),
                        Math.ceilDiv(
                                craft.result().getMaxStackSize(), craft.result().getCount()));
            default -> table.order(central.getBlockPos(), craft.slot(), 1);
        }
    }

    /** Called on the server with what the client asked: the target may be anything. */
    public void act(Player player, CentralActionPayload.Action action, int target) {
        if (central == null) {
            return;
        }
        switch (action) {
            case SELECT -> {
                var sources = inventories.sources();
                selected = target >= 0 && target < sources.size()
                        ? sources.get(target).pos()
                        : null;
            }
            case TAKE, TAKE_HALF, TAKE_TO_INVENTORY -> {
                ItemStack item = items.get(target);
                if (item != null) {
                    take(player, action, item);
                }
            }
            case CRAFT, CRAFT_STACK, CANCEL_CRAFT -> order(action, target);
            case INSERT, INSERT_ONE -> {
                ItemStack carried = getCarried();
                if (!carried.isEmpty()) {
                    ItemStack offered =
                            action == CentralActionPayload.Action.INSERT ? carried : carried.copyWithCount(1);
                    carried.shrink(network().insert(selected, offered));
                }
            }
        }
        refreshNow();
        broadcastChanges();
    }

    private void refreshNow() {
        nextRefresh = 0;
    }

    private void take(Player player, CentralActionPayload.Action action, ItemStack item) {
        int count = item.getMaxStackSize();
        if (action == CentralActionPayload.Action.TAKE_TO_INVENTORY) {
            int taken = network().extract(selected, item, Math.min(count, roomFor(item)));
            if (taken > 0) {
                ItemStack stack = item.copyWithCount(taken);
                moveItemStackTo(stack, PLAYER_START, slots.size(), true);
                // Never lost, should a slot accept less than expected.
                player.getInventory().placeItemBackInInventory(stack);
            }
        } else if (getCarried().isEmpty()) {
            if (action == CentralActionPayload.Action.TAKE_HALF) {
                count = (int) (Math.min(count, counts.getLong(item)) + 1) / 2;
            }
            int taken = network().extract(selected, item, count);
            if (taken > 0) {
                setCarried(item.copyWithCount(taken));
            }
        }
    }

    private int roomFor(ItemStack item) {
        int room = 0;
        for (Slot slot : slots.subList(PLAYER_START, slots.size())) {
            ItemStack stack = slot.getItem();
            if (stack.isEmpty()) {
                return item.getMaxStackSize();
            }
            if (ItemStack.isSameItemSameComponents(stack, item)) {
                room += Math.max(0, stack.getMaxStackSize() - stack.getCount());
            }
        }
        return room;
    }

    /** From the player: to the module slots, else into the network. The client waits for the server to know the result. */
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        ItemStack stack = slot.getItem();
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        boolean moved = index < PLAYER_START
                ? moveItemStackTo(stack, PLAYER_START, slots.size(), true)
                : moveItemStackTo(stack, 0, PLAYER_START, false);
        if (!moved && index >= PLAYER_START && central != null) {
            stack.shrink(network().insert(selected, stack));
            refreshNow();
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return central == null || Container.stillValidBlockEntity(central, player);
    }
}
