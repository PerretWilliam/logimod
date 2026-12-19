package fr.perret.logimod.registry;

import fr.perret.logimod.LogiMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;

public final class ModTags {
    /** Items accepted by the module slots of chests. Furnaces take the items of their own modules. */
    public static final TagKey<Item> CHEST_MODULES = TagKey.create(Registries.ITEM, LogiMod.id("chest_modules"));

    public static final TagKey<Item> CENTRAL_MODULES = TagKey.create(Registries.ITEM, LogiMod.id("central_modules"));

    /** Conventional tag: the wrench of any mod configures pipes. */
    public static final TagKey<Item> WRENCHES =
            TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", "tools/wrench"));

    /** Conventional tags: the only items whose result the duplication module may double. */
    public static final TagKey<Item> ORES =
            TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", "ores"));

    public static final TagKey<Item> RAW_MATERIALS =
            TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", "raw_materials"));

    private ModTags() {}
}
