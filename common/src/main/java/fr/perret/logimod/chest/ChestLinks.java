package fr.perret.logimod.chest;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

/**
 * Contents of the linked chests, saved with the world and not in their chunks: each end works in any dimension, whether
 * the other one is loaded or not.
 *
 * <p>A link whose other end was broken stays here with one end until that chest is broken too: it may be in an unloaded
 * chunk, which cannot take its items back.
 */
final class ChestLinks extends SavedData {
    private static final String NAME = "logimod_chest_links";
    private static final Factory<ChestLinks> FACTORY = new Factory<>(ChestLinks::new, ChestLinks::load, null);

    /** Both ends use these very objects as their contents. */
    static final class Link {
        private final UUID id;
        private final List<GlobalPos> ends;
        private NonNullList<ItemStack> items;
        private SimpleContainer modules;

        private Link(UUID id, List<GlobalPos> ends, NonNullList<ItemStack> items, SimpleContainer modules) {
            this.id = id;
            this.ends = new ArrayList<>(ends);
            this.items = items;
            this.modules = modules;
        }

        UUID id() {
            return id;
        }

        NonNullList<ItemStack> items() {
            return items;
        }

        SimpleContainer modules() {
            return modules;
        }

        boolean isPair() {
            return ends.size() == 2;
        }
    }

    private final Map<UUID, Link> links = new HashMap<>();
    private @Nullable MinecraftServer server;

    static ChestLinks get(MinecraftServer server) {
        ChestLinks links = server.overworld().getDataStorage().computeIfAbsent(FACTORY, NAME);
        links.server = server;
        return links;
    }

    /** The contents are moved from the chest that has some. */
    Link create(GlobalPos first, GlobalPos second, NonNullList<ItemStack> items, SimpleContainer modules) {
        SimpleContainer shared = new SimpleContainer(modules.getContainerSize());
        for (int i = 0; i < shared.getContainerSize(); i++) {
            shared.setItem(i, modules.getItem(i));
        }
        Link link = add(new Link(UUID.randomUUID(), List.of(first, second), items, shared));
        setDirty();
        return link;
    }

    private Link add(Link link) {
        links.put(link.id, link);
        listen(link);
        return link;
    }

    private void listen(Link link) {
        link.modules.addListener(
                container -> loadedEnds(link).stream().findFirst().ifPresent(ChestBlockEntity::modulesChanged));
    }

    /** Replaces the contents of a link by larger ones; its ends must then take them again. */
    void replaceContents(Link link, NonNullList<ItemStack> items, SimpleContainer modules) {
        link.items = items;
        link.modules = modules;
        listen(link);
        setDirty();
    }

    List<GlobalPos> ends(Link link) {
        return List.copyOf(link.ends);
    }

    /** Null if the chest at this position is not an end of the link: a copy of a linked chest is not linked. */
    @Nullable
    Link find(UUID id, GlobalPos end) {
        Link link = links.get(id);
        return link != null && link.ends.contains(end) ? link : null;
    }

    /** @return whether the contents stay with the other end */
    boolean leave(Link link, GlobalPos end) {
        link.ends.remove(end);
        if (link.ends.isEmpty()) {
            links.remove(link.id);
        }
        setDirty();
        return !link.ends.isEmpty();
    }

    List<ChestBlockEntity> loadedEnds(Link link) {
        List<ChestBlockEntity> chests = new ArrayList<>(2);
        for (GlobalPos end : link.ends) {
            var level = server == null ? null : server.getLevel(end.dimension());
            if (level != null
                    && level.isLoaded(end.pos())
                    && level.getBlockEntity(end.pos()) instanceof ChestBlockEntity chest
                    && chest.link() == link) {
                chests.add(chest);
            }
        }
        return chests;
    }

    static ChestLinks load(CompoundTag tag, HolderLookup.Provider registries) {
        ChestLinks links = new ChestLinks();
        for (Tag element : tag.getList("links", Tag.TAG_COMPOUND)) {
            CompoundTag linkTag = (CompoundTag) element;
            List<GlobalPos> ends = GlobalPos.CODEC
                    .listOf()
                    .parse(NbtOps.INSTANCE, linkTag.get("ends"))
                    .getOrThrow();
            NonNullList<ItemStack> items = NonNullList.withSize(linkTag.getInt("size"), ItemStack.EMPTY);
            ContainerHelper.loadAllItems(linkTag, items, registries);
            CompoundTag modulesTag = linkTag.getCompound("modules");
            SimpleContainer modules = new SimpleContainer(modulesTag.getInt("size"));
            ContainerHelper.loadAllItems(modulesTag, modules.getItems(), registries);
            links.add(new Link(linkTag.getUUID("id"), ends, items, modules));
        }
        return links;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (Link link : links.values()) {
            CompoundTag linkTag = new CompoundTag();
            linkTag.putUUID("id", link.id);
            linkTag.put(
                    "ends",
                    GlobalPos.CODEC
                            .listOf()
                            .encodeStart(NbtOps.INSTANCE, link.ends)
                            .getOrThrow());
            ChestBlockEntity.saveContents(linkTag, link.items, link.modules, registries);
            list.add(linkTag);
        }
        tag.put("links", list);
        return tag;
    }
}
