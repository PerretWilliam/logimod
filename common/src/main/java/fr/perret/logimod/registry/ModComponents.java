package fr.perret.logimod.registry;

import fr.perret.logimod.LogiMod;
import fr.perret.logimod.material.Material;
import java.util.function.BiConsumer;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;

public final class ModComponents {
    public static final DataComponentType<ResourceKey<Material>> MATERIAL =
            DataComponentType.<ResourceKey<Material>>builder()
                    .persistent(ResourceKey.codec(Material.REGISTRY))
                    .networkSynchronized(ResourceKey.streamCodec(Material.REGISTRY))
                    .build();

    private ModComponents() {}

    public static void register(BiConsumer<ResourceLocation, DataComponentType<?>> registry) {
        registry.accept(LogiMod.id("material"), MATERIAL);
    }
}
