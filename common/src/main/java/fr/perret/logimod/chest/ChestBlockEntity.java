package fr.perret.logimod.chest;

import fr.perret.logimod.material.Material;
import fr.perret.logimod.material.MaterialBlockItem;
import fr.perret.logimod.material.MaterialHolder;
import fr.perret.logimod.registry.ModBlockEntities;
import fr.perret.logimod.registry.ModComponents;
import fr.perret.logimod.registry.ModItems;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.ChestLidController;
import net.minecraft.world.level.block.entity.ContainerOpenersCounter;
import net.minecraft.world.level.block.entity.LidBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import org.jetbrains.annotations.Nullable;

/**
 * Inventory of a chest. Its size comes from the material when the chest is placed and is saved with it, so a data pack
 * that shrinks a material never deletes the items of chests already placed.
 *
 * <p>Each half of a double chest owns and saves its own items and modules ({@link #getItems()}, {@link #modules()}), but
 * the {@link net.minecraft.world.Container} methods of both show the whole: menus, hoppers, pipes and comparators need no
 * special case. If the other half is in an unloaded chunk, only this one is shown.
 *
 * <p>The items and modules of a linked chest are those of its {@link ChestLinks.Link}, which saves them. Each half of a
 * double chest has its own link.
 */
public class ChestBlockEntity extends BaseContainerBlockEntity
        implements WorldlyContainer, LidBlockEntity, MaterialHolder {
    private static final String MATERIAL_TAG = "material";
    private static final String SIZE_TAG = "size";
    private static final String MODULES_TAG = "modules";
    private static final String LINK_TAG = "link";
    private static final String LINKED_TAG = "linked";
    private static final int OPEN_COUNT_EVENT = 1;
    /** Groups the items that arrive together, so that the contents are only searched once. */
    private static final int COMPACT_DELAY = 10;

    private @Nullable ResourceKey<Material> material;
    private NonNullList<ItemStack> items = NonNullList.create();
    private SimpleContainer modules = new SimpleContainer(0);
    private int[] slotsForFaces = new int[0];
    /** Last known other half, checked at each use: looking it up for every slot would be slow. */
    private @Nullable ChestBlockEntity partner;

    /** Saved in place of the contents; the link itself is only known once the chest is in a level. */
    private @Nullable UUID linkId;

    private @Nullable ChestLinks.Link link;
    /** Only set on the client. */
    private boolean shownAsLinked;

    private final ChestLidController lid = new ChestLidController();
    private final ContainerOpenersCounter openers = new ContainerOpenersCounter() {
        @Override
        protected void onOpen(Level level, BlockPos pos, BlockState state) {
            if (!isOpenAtOtherEnd()) {
                sort();
            }
            playSound(level, SoundEvents.CHEST_OPEN);
        }

        @Override
        protected void onClose(Level level, BlockPos pos, BlockState state) {
            playSound(level, SoundEvents.CHEST_CLOSE);
        }

        @Override
        protected void openerCountChanged(Level level, BlockPos pos, BlockState state, int count, int openCount) {
            level.blockEvent(pos, state.getBlock(), OPEN_COUNT_EVENT, openCount);
        }

        @Override
        protected boolean isOwnContainer(Player player) {
            return player.containerMenu instanceof ChestMenu menu && menu.isFor(ChestBlockEntity.this);
        }
    };

    public ChestBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CHEST, pos, state);
    }

    @Override
    public @Nullable ResourceKey<Material> materialKey() {
        return material;
    }

    /** Modules of this half only. */
    public SimpleContainer modules() {
        return modules;
    }

    /** Modules of the whole chest. */
    Container allModules() {
        var other = partner();
        return other == null ? modules : new CompoundContainer(first().modules, first().partner().modules);
    }

    /** The other half of a double chest; null for a single chest, or if the other half is not loaded. */
    public @Nullable ChestBlockEntity partner() {
        Direction side = ChestBlock.partnerSide(getBlockState());
        if (side == null || level == null) {
            return null;
        }
        if (partner == null || !isPartner(partner)) {
            BlockPos pos = worldPosition.relative(side);
            partner = level.isLoaded(pos)
                            && level.getBlockEntity(pos) instanceof ChestBlockEntity other
                            && isPartner(other)
                    ? other
                    : null;
        }
        return partner;
    }

    private boolean isPartner(ChestBlockEntity other) {
        BlockState state = getBlockState();
        BlockState otherState = other.getBlockState();
        return !other.remove
                && otherState.getValue(ChestBlock.TYPE)
                        == state.getValue(ChestBlock.TYPE).getOpposite()
                && otherState.getValue(ChestBlock.FACING) == state.getValue(ChestBlock.FACING)
                && Objects.equals(other.material, material);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void setBlockState(BlockState state) {
        super.setBlockState(state);
        partner = null;
    }

    /** The half whose items come first, as in vanilla. */
    private ChestBlockEntity first() {
        return getBlockState().getValue(ChestBlock.TYPE) == ChestType.LEFT && partner() != null ? partner() : this;
    }

    public void setMaterial(ResourceKey<Material> material) {
        this.material = material;
        sizeFromMaterial();
        setChanged();
        syncToClients();
    }

    private void syncToClients() {
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Nullable
    ChestLinks.Link link() {
        return link;
    }

    /** Whether another chest shares the contents of this half. */
    public boolean isLinked() {
        return link == null ? shownAsLinked : link.isPair();
    }

    private GlobalPos globalPos() {
        return GlobalPos.of(level.dimension(), worldPosition);
    }

    private void attach(ChestLinks.Link link) {
        this.link = link;
        linkId = link.id();
        items = link.items();
        modules = link.modules();
    }

    /** A chest that is not an end of the link it was saved with is a copy: it stays empty. */
    private void findLink() {
        if (linkId != null && level instanceof ServerLevel serverLevel) {
            var found = ChestLinks.get(serverLevel.getServer()).find(linkId, globalPos());
            if (found == null) {
                linkId = null;
            } else {
                attach(found);
            }
        }
    }

    /** Leaves the contents to the other end and empties this one; the last end keeps them. */
    void unlink() {
        if (link == null || !(level instanceof ServerLevel serverLevel)) {
            return;
        }
        ChestLinks links = ChestLinks.get(serverLevel.getServer());
        ChestLinks.Link left = link;
        link = null;
        linkId = null;
        if (links.leave(left, globalPos())) {
            resize(items.size(), modules.getContainerSize());
            links.loadedEnds(left).forEach(ChestBlockEntity::changedForAll);
        }
    }

    private void changedForAll() {
        setChanged();
        syncToClients();
    }

    boolean hasContents() {
        return !modules.isEmpty() || items.stream().anyMatch(stack -> !stack.isEmpty());
    }

    /** Same material, both single or both double, and as many slots: these may differ if a data pack changed them. */
    static boolean canLink(List<ChestBlockEntity> first, List<ChestBlockEntity> second) {
        return first.size() == second.size()
                && IntStream.range(0, first.size()).allMatch(i -> {
                    ChestBlockEntity a = first.get(i);
                    ChestBlockEntity b = second.get(i);
                    return Objects.equals(a.material, b.material)
                            && a.items.size() == b.items.size()
                            && a.modules.getContainerSize() == b.modules.getContainerSize();
                });
    }

    /** One of the two must be empty, see {@link #canLink} for the other conditions. */
    static void link(MinecraftServer server, ChestBlockEntity first, ChestBlockEntity second) {
        // A chest whose other end was broken still has its contents in the old link.
        first.unlink();
        second.unlink();
        ChestBlockEntity source = first.hasContents() ? first : second;
        ChestLinks.Link link =
                ChestLinks.get(server).create(first.globalPos(), second.globalPos(), source.items, source.modules);
        first.attach(link);
        second.attach(link);
        first.changedForAll();
        second.changedForAll();
        // From now on the chunks only save the id of the link: it must not be lost in a crash after they unload.
        server.overworld().getDataStorage().save();
    }

    /**
     * The chest at a position, its other half and every chest linked to them, which must all have the same material.
     * Loads their chunks for this call.
     */
    static List<ChestBlockEntity> connected(ServerLevel level, BlockPos pos) {
        List<ChestBlockEntity> chests = new ArrayList<>();
        Deque<GlobalPos> toVisit = new ArrayDeque<>(List.of(GlobalPos.of(level.dimension(), pos)));
        while (!toVisit.isEmpty()) {
            GlobalPos next = toVisit.remove();
            ServerLevel nextLevel = level.getServer().getLevel(next.dimension());
            if (nextLevel == null
                    || !(nextLevel.getBlockEntity(next.pos()) instanceof ChestBlockEntity chest)
                    || chests.contains(chest)) {
                continue;
            }
            chests.add(chest);
            Direction side = ChestBlock.partnerSide(chest.getBlockState());
            if (side != null) {
                toVisit.add(GlobalPos.of(next.dimension(), next.pos().relative(side)));
            }
            if (chest.link != null) {
                toVisit.addAll(ChestLinks.get(level.getServer()).ends(chest.link));
            }
        }
        return chests;
    }

    /** Changes the material of chests that keep their contents. The size never shrinks, whatever the material says. */
    static void upgrade(
            MinecraftServer server, List<ChestBlockEntity> chests, ResourceKey<Material> material, Material.Chest to) {
        for (ChestBlockEntity chest : chests) {
            if (chest.link != null && chest.items != chest.link.items()) {
                // The other end already made the shared contents larger.
                chest.attach(chest.link);
            } else {
                NonNullList<ItemStack> oldItems = chest.items;
                SimpleContainer oldModules = chest.modules;
                chest.resize(
                        Math.max(to.slots(), oldItems.size()),
                        Math.max(to.moduleSlots(), oldModules.getContainerSize()));
                for (int i = 0; i < oldItems.size(); i++) {
                    chest.items.set(i, oldItems.get(i));
                }
                for (int i = 0; i < oldModules.getContainerSize(); i++) {
                    chest.modules.getItems().set(i, oldModules.getItem(i));
                }
                if (chest.link != null) {
                    SimpleContainer shared =
                            new SimpleContainer(chest.modules.getItems().toArray(ItemStack[]::new));
                    ChestLinks.get(server).replaceContents(chest.link, chest.items, shared);
                    chest.attach(chest.link);
                }
            }
            chest.material = material;
        }
        // Once they all have their new material: the halves of a double chest are only joined if it is the same.
        chests.forEach(ChestBlockEntity::changedForAll);
    }

    private List<ChestBlockEntity> halves() {
        var other = partner();
        return other == null ? List.of(this) : List.of(this, other);
    }

    /** Whether items moved from one chest to the other would come back where they were. */
    public boolean sharesContentsWith(ChestBlockEntity other) {
        return halves().stream()
                .anyMatch(half -> half.link != null
                        && other.halves().stream().anyMatch(otherHalf -> otherHalf.link == half.link));
    }

    private boolean isOpenAtOtherEnd() {
        List<ChestBlockEntity> halves = halves();
        return level instanceof ServerLevel serverLevel
                && halves.stream()
                        .filter(half -> half.link != null)
                        .flatMap(half -> ChestLinks.get(serverLevel.getServer()).loadedEnds(half.link).stream())
                        .anyMatch(end -> !halves.contains(end) && end.openers.getOpenerCount() > 0);
    }

    /** Called when a command replaces the block: the other end keeps the contents. */
    @Override
    public void clearContent() {
        unlink();
        super.clearContent();
    }

    @Override
    public void setLevel(Level level) {
        super.setLevel(level);
        findLink();
        sizeFromMaterial();
    }

    /** Sizes a new chest from its material. Does nothing once sized: the size of a placed chest never changes. */
    private void sizeFromMaterial() {
        if (!items.isEmpty()) {
            return;
        }
        material().flatMap(Material::chest).ifPresent(chest -> {
            resize(chest.slots(), chest.moduleSlots());
            setChanged();
        });
    }

    private void resize(int slots, int moduleSlots) {
        items = NonNullList.withSize(slots, ItemStack.EMPTY);
        modules = new SimpleContainer(moduleSlots);
        modules.addListener(container -> modulesChanged());
    }

    void modulesChanged() {
        sort();
        setChanged();
    }

    private boolean hasModule(Item module) {
        return allModules().hasAnyMatching(stack -> stack.is(module));
    }

    /** Only when the chest is opened or its modules change: items never move under the cursor of a player. */
    private void sort() {
        if (level != null && !level.isClientSide && hasModule(ModItems.SORTING_MODULE)) {
            NonNullList<ItemStack> contents = contents();
            ChestModules.sort(contents);
            setContents(contents);
        }
    }

    /** The stacks of the whole chest, in slot order. */
    private NonNullList<ItemStack> contents() {
        NonNullList<ItemStack> contents = NonNullList.withSize(getContainerSize(), ItemStack.EMPTY);
        for (int i = 0; i < contents.size(); i++) {
            contents.set(i, getItem(i));
        }
        return contents;
    }

    private void setContents(NonNullList<ItemStack> contents) {
        for (int i = 0; i < contents.size(); i++) {
            half(i).items.set(index(i), contents.get(i));
        }
        setChanged();
    }

    private void markChanged() {
        super.setChanged();
        if (link != null && level instanceof ServerLevel serverLevel) {
            ChestLinks links = ChestLinks.get(serverLevel.getServer());
            links.setDirty();
            for (ChestBlockEntity end : links.loadedEnds(link)) {
                if (end != this) {
                    end.markChunkChanged();
                }
            }
        }
    }

    /** Also updates the comparators. */
    private void markChunkChanged() {
        super.setChanged();
    }

    /** Either half may hold the items that changed: both are saved and update their comparators. */
    @Override
    public void setChanged() {
        markChanged();
        var other = partner();
        if (other != null) {
            other.markChanged();
        }
        if (level != null && !level.isClientSide && hasModule(ModItems.COMPACTING_MODULE)) {
            level.scheduleTick(worldPosition, getBlockState().getBlock(), COMPACT_DELAY);
        }
    }

    void compact() {
        if (hasModule(ModItems.COMPACTING_MODULE)) {
            NonNullList<ItemStack> contents = contents();
            if (ChestModules.compact(level, contents)) {
                setContents(contents);
            }
        }
    }

    /** Both halves open together: only one is heard. */
    private void playSound(Level level, SoundEvent sound) {
        if (first() != this) {
            return;
        }
        level.playSound(null, worldPosition, sound, SoundSource.BLOCKS, 0.5F, level.random.nextFloat() * 0.1F + 0.9F);
    }

    public static void lidAnimateTick(Level level, BlockPos pos, BlockState state, ChestBlockEntity chest) {
        chest.lid.tickLid();
    }

    @Override
    public float getOpenNess(float partialTick) {
        return lid.getOpenness(partialTick);
    }

    @Override
    public boolean triggerEvent(int id, int type) {
        if (id == OPEN_COUNT_EVENT) {
            lid.shouldBeOpen(type > 0);
            return true;
        }
        return super.triggerEvent(id, type);
    }

    /** This half only: the menu opens both. */
    @Override
    public void startOpen(Player player) {
        if (!remove && !player.isSpectator()) {
            openers.incrementOpeners(player, level, worldPosition, getBlockState());
        }
    }

    @Override
    public void stopOpen(Player player) {
        if (!remove && !player.isSpectator()) {
            openers.decrementOpeners(player, level, worldPosition, getBlockState());
        }
    }

    /** Closes the lid if a player left without closing the menu (scheduled by the openers counter). */
    public void recheckOpen() {
        if (!remove) {
            openers.recheckOpeners(level, worldPosition, getBlockState());
        }
    }

    /** Name given in an anvil to this half, else to the other one. */
    public @Nullable Component sharedName() {
        var other = partner();
        return getCustomName() != null || other == null ? getCustomName() : other.getCustomName();
    }

    @Override
    public Component getDisplayName() {
        return sharedName() == null ? getName() : sharedName();
    }

    @Override
    protected Component getDefaultName() {
        Block block = getBlockState().getBlock();
        return material == null ? block.getName() : MaterialBlockItem.name(block, material);
    }

    /** Items of this half only: what it saves and drops. */
    @Override
    protected NonNullList<ItemStack> getItems() {
        return items;
    }

    @Override
    protected void setItems(NonNullList<ItemStack> items) {
        this.items = items;
    }

    /** The half that holds this slot of the whole chest. */
    private ChestBlockEntity half(int slot) {
        ChestBlockEntity first = first();
        return slot < first.items.size() || first.partner() == null ? first : first.partner();
    }

    private int index(int slot) {
        ChestBlockEntity first = first();
        return half(slot) == first ? slot : slot - first.items.size();
    }

    @Override
    public int getContainerSize() {
        var other = partner();
        return items.size() + (other == null ? 0 : other.items.size());
    }

    @Override
    public boolean isEmpty() {
        var other = partner();
        return super.isEmpty() && (other == null || other.items.stream().allMatch(ItemStack::isEmpty));
    }

    @Override
    public ItemStack getItem(int slot) {
        return half(slot).items.get(index(slot));
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        ItemStack removed = ContainerHelper.removeItem(half(slot).items, index(slot), amount);
        if (!removed.isEmpty()) {
            setChanged();
        }
        return removed;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        return ContainerHelper.takeItem(half(slot).items, index(slot));
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        half(slot).items.set(index(slot), stack);
        stack.limitSize(getMaxStackSize(stack));
        setChanged();
    }

    @Override
    protected AbstractContainerMenu createMenu(int containerId, Inventory inventory) {
        return ChestMenu.server(containerId, inventory, this);
    }

    @Override
    public int[] getSlotsForFace(Direction side) {
        int size = getContainerSize();
        if (slotsForFaces.length != size) {
            slotsForFaces = IntStream.range(0, size).toArray();
        }
        return slotsForFaces;
    }

    /** Pipes and hoppers go through here, unlike players: see {@link FilterModuleItem}. */
    @Override
    public boolean canPlaceItemThroughFace(int slot, ItemStack stack, @Nullable Direction side) {
        boolean filtered = false;
        Container allModules = allModules();
        for (int i = 0; i < allModules.getContainerSize(); i++) {
            var filter = FilterModuleItem.filter(allModules.getItem(i));
            if (filter.stream().anyMatch(stack.getItemHolder()::is)) {
                return true;
            }
            filtered |= !filter.isEmpty();
        }
        return !filtered;
    }

    @Override
    public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) {
        return true;
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        material = input.get(ModComponents.MATERIAL);
        sizeFromMaterial();
        super.applyImplicitComponents(input);
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        if (material != null) {
            components.set(ModComponents.MATERIAL, material);
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public void removeComponentsFromTag(CompoundTag tag) {
        super.removeComponentsFromTag(tag);
        tag.remove(MATERIAL_TAG);
        tag.remove(LINK_TAG);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (material != null) {
            tag.putString(MATERIAL_TAG, material.location().toString());
        }
        if (linkId == null) {
            saveContents(tag, items, modules, registries);
        } else {
            tag.putUUID(LINK_TAG, linkId);
            saveContents(
                    tag,
                    NonNullList.withSize(items.size(), ItemStack.EMPTY),
                    new SimpleContainer(modules.getContainerSize()),
                    registries);
        }
    }

    static void saveContents(
            CompoundTag tag, NonNullList<ItemStack> items, SimpleContainer modules, HolderLookup.Provider registries) {
        tag.putInt(SIZE_TAG, items.size());
        ContainerHelper.saveAllItems(tag, items, registries);
        CompoundTag modulesTag = new CompoundTag();
        modulesTag.putInt(SIZE_TAG, modules.getContainerSize());
        ContainerHelper.saveAllItems(modulesTag, modules.getItems(), registries);
        tag.put(MODULES_TAG, modulesTag);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        ResourceLocation id = ResourceLocation.tryParse(tag.getString(MATERIAL_TAG));
        material = id == null ? null : ResourceKey.create(Material.REGISTRY, id);
        // The client only receives the update tag below, without size or items: it keeps its inventory empty.
        if (tag.contains(SIZE_TAG)) {
            CompoundTag modulesTag = tag.getCompound(MODULES_TAG);
            resize(tag.getInt(SIZE_TAG), modulesTag.getInt(SIZE_TAG));
            ContainerHelper.loadAllItems(tag, items, registries);
            ContainerHelper.loadAllItems(modulesTag, modules.getItems(), registries);
            link = null;
            linkId = tag.hasUUID(LINK_TAG) ? tag.getUUID(LINK_TAG) : null;
            findLink();
        } else {
            shownAsLinked = tag.getBoolean(LINKED_TAG);
        }
        if (level != null && level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_IMMEDIATE);
        }
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /** What the renderer shows only: the contents reach a client through the menu, when it opens the chest. */
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        if (material != null) {
            tag.putString(MATERIAL_TAG, material.location().toString());
        }
        if (getCustomName() != null) {
            tag.putString("CustomName", Component.Serializer.toJson(getCustomName(), registries));
        }
        tag.putBoolean(LINKED_TAG, isLinked());
        return tag;
    }
}
