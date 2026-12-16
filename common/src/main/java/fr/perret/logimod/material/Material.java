package fr.perret.logimod.material;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.perret.logimod.LogiMod;
import java.util.Optional;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceKey;

/**
 * A material, loaded from {@code data/<namespace>/logimod/material/<id>.json} and synced to clients.
 *
 * <p>Format: {@code {"color": "#RRGGBB"}}. Each feature adds its own optional section (chest, furnace, pipe...) in the
 * phase that introduces it.
 */
public record Material(int color) {
    public static final ResourceKey<Registry<Material>> REGISTRY =
            ResourceKey.createRegistryKey(LogiMod.id("material"));

    private static final Codec<Integer> COLOR_CODEC = Codec.STRING.comapFlatMap(
            value -> HexColor.parse(value).stream()
                    .boxed()
                    .findFirst()
                    .map(DataResult::success)
                    .orElseGet(() -> DataResult.error(() -> "Invalid color, expected #RRGGBB: " + value)),
            HexColor::format);

    public static final Codec<Material> CODEC = RecordCodecBuilder.create(
            instance -> instance.group(COLOR_CODEC.fieldOf("color").forGetter(Material::color))
                    .apply(instance, Material::new));

    public static Optional<Material> resolve(RegistryAccess registries, ResourceKey<Material> key) {
        return registries.registry(REGISTRY).flatMap(registry -> registry.getOptional(key));
    }
}
