package fr.perret.logimod.registry;

import fr.perret.logimod.LogiMod;
import fr.perret.logimod.chest.FilterModuleItem;
import fr.perret.logimod.material.Material;
import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.component.ItemContainerContents;

public final class ModComponents {
    public static final DataComponentType<ResourceKey<Material>> MATERIAL =
            DataComponentType.<ResourceKey<Material>>builder()
                    .persistent(ResourceKey.codec(Material.REGISTRY))
                    .networkSynchronized(ResourceKey.streamCodec(Material.REGISTRY))
                    .build();

    /** Items of a filter module, by key: an item whose mod was removed does not break the module. */
    public static final DataComponentType<List<ResourceKey<Item>>> FILTER =
            DataComponentType.<List<ResourceKey<Item>>>builder()
                    .persistent(ResourceKey.codec(Registries.ITEM).sizeLimitedListOf(FilterModuleItem.MAX_ITEMS))
                    .networkSynchronized(ResourceKey.streamCodec(Registries.ITEM)
                            .apply(ByteBufCodecs.list(FilterModuleItem.MAX_ITEMS)))
                    .build();

    /** First chest chosen with a linking tool. */
    public static final DataComponentType<GlobalPos> LINK_START = DataComponentType.<GlobalPos>builder()
            .persistent(GlobalPos.CODEC)
            .networkSynchronized(GlobalPos.STREAM_CODEC)
            .build();

    /** Grid of a recipe module, then what it crafts. */
    public static final DataComponentType<ItemContainerContents> RECIPE =
            DataComponentType.<ItemContainerContents>builder()
                    .persistent(ItemContainerContents.CODEC)
                    .networkSynchronized(ItemContainerContents.STREAM_CODEC)
                    .build();

    private ModComponents() {}

    public static void register(BiConsumer<ResourceLocation, DataComponentType<?>> registry) {
        registry.accept(LogiMod.id("material"), MATERIAL);
        registry.accept(LogiMod.id("filter"), FILTER);
        registry.accept(LogiMod.id("link_start"), LINK_START);
        registry.accept(LogiMod.id("recipe"), RECIPE);
    }
}
