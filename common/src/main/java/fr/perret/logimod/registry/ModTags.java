package fr.perret.logimod.registry;

import fr.perret.logimod.LogiMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;

public final class ModTags {
    /** Items accepted by the module slots of chests and furnaces. */
    public static final TagKey<Item> MODULES = TagKey.create(Registries.ITEM, LogiMod.id("modules"));

    private ModTags() {}
}
