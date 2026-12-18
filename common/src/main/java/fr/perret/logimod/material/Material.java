package fr.perret.logimod.material;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.perret.logimod.LogiMod;
import fr.perret.logimod.pipe.PipeSpeed;
import java.util.Optional;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.ExtraCodecs;

/**
 * A material, loaded from {@code data/<namespace>/logimod/material/<id>.json} and synced to clients.
 *
 * <p>Format:
 *
 * <pre>{@code
 * {
 *   "color": "#RRGGBB",          // tint of the grayscale textures
 *   "texture": "minecraft:block/iron_block", // optional block texture the chest faces are cut from
 *   "hardness": 5.0,             // mining time of every block made of this material
 *   "blast_resistance": 1200.0,  // optional, defaults to the hardness (obsidian: 1200)
 *   "chest": {                   // optional: no section, no chest of this material
 *     "slots": 54,               // multiple of 9; above 54 the chest is paginated
 *     "module_slots": 2          // 0 to 4
 *   },
 *   "pipe": {                    // optional: no section, no pipe of this material
 *     "interval_ticks": 10,      // ticks between two transfers
 *     "ticks_per_block": 0.2,    // ticks added per block of distance, above 0
 *     "items_per_op": 8          // items moved by one transfer
 *   }
 * }
 * }</pre>
 *
 * <p>The name shown in game is the translation key {@code material.<namespace>.<id>}, falling back to the id.
 */
public record Material(
        int color,
        Optional<ResourceLocation> texture,
        float hardness,
        Optional<Float> blastResistance,
        Optional<Chest> chest,
        Optional<PipeSpeed> pipe) {
    public static final ResourceKey<Registry<Material>> REGISTRY =
            ResourceKey.createRegistryKey(LogiMod.id("material"));
    public static final int DEFAULT_COLOR = 0xFFFFFF;

    private static final Codec<Integer> COLOR_CODEC = Codec.STRING.comapFlatMap(
            value -> HexColor.parse(value).stream()
                    .boxed()
                    .findFirst()
                    .map(DataResult::success)
                    .orElseGet(() -> DataResult.error(() -> "Invalid color, expected #RRGGBB: " + value)),
            HexColor::format);

    private static final Codec<PipeSpeed> PIPE_CODEC = RecordCodecBuilder.create(instance -> instance.group(
                    ExtraCodecs.POSITIVE_INT.fieldOf("interval_ticks").forGetter(PipeSpeed::intervalTicks),
                    ExtraCodecs.POSITIVE_FLOAT.fieldOf("ticks_per_block").forGetter(PipeSpeed::ticksPerBlock),
                    ExtraCodecs.POSITIVE_INT.fieldOf("items_per_op").forGetter(PipeSpeed::itemsPerOp))
            .apply(instance, PipeSpeed::new));

    public static final Codec<Material> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                    COLOR_CODEC.fieldOf("color").forGetter(Material::color),
                    ResourceLocation.CODEC.optionalFieldOf("texture").forGetter(Material::texture),
                    Codec.floatRange(0.0F, Float.MAX_VALUE).fieldOf("hardness").forGetter(Material::hardness),
                    Codec.floatRange(0.0F, Float.MAX_VALUE)
                            .optionalFieldOf("blast_resistance")
                            .forGetter(Material::blastResistance),
                    Chest.CODEC.optionalFieldOf("chest").forGetter(Material::chest),
                    PIPE_CODEC.optionalFieldOf("pipe").forGetter(Material::pipe))
            .apply(instance, Material::new));

    /** Resistance to explosions; defaults to the hardness, as for vanilla blocks built with a single strength. */
    public float explosionResistance() {
        return blastResistance.orElse(hardness);
    }

    public static Optional<Material> resolve(RegistryAccess registries, ResourceKey<Material> key) {
        return registries.registry(REGISTRY).flatMap(registry -> registry.getOptional(key));
    }

    public static Component displayName(ResourceKey<Material> key) {
        var id = key.location();
        return Component.translatableWithFallback("material." + id.getNamespace() + "." + id.getPath(), id.getPath());
    }

    public record Chest(int slots, int moduleSlots) {
        public static final int MAX_MODULE_SLOTS = 4;

        public static final Codec<Chest> CODEC = RecordCodecBuilder.<Chest>create(instance -> instance.group(
                                Codec.intRange(9, 9 * 6 * 64).fieldOf("slots").forGetter(Chest::slots),
                                Codec.intRange(0, MAX_MODULE_SLOTS)
                                        .fieldOf("module_slots")
                                        .forGetter(Chest::moduleSlots))
                        .apply(instance, Chest::new))
                .validate(chest -> chest.slots() % 9 == 0
                        ? DataResult.success(chest)
                        : DataResult.error(() -> "Chest slots must be a multiple of 9: " + chest.slots()));
    }
}
