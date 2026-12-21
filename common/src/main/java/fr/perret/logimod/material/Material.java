package fr.perret.logimod.material;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.perret.logimod.LogiMod;
import fr.perret.logimod.furnace.FurnaceModuleType;
import fr.perret.logimod.furnace.FurnaceStats;
import fr.perret.logimod.pipe.PipeSpeed;
import fr.perret.logimod.registry.ModComponents;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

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
 *     "slots": 54,               // multiple of 9; above 54 the screen scrolls
 *     "module_slots": 2,         // 0 to 4
 *     "upgrades_from": ["logimod:copper"] // optional: placed chests that a chest upgrade turns into this one
 *   },
 *   "pipe": {                    // optional: no section, no pipe of this material
 *     "interval_ticks": 10,      // ticks between two transfers
 *     "ticks_per_block": 0.2,    // ticks added per block of distance, above 0
 *     "items_per_op": 8          // items moved by one transfer
 *   },
 *   "fluid_pipe": {              // optional: no section, no fluid pipe of this material
 *     "interval_ticks": 20,      // ticks between two transfers
 *     "ticks_per_block": 0.2,    // ticks added per block of distance, above 0
 *     "mb_per_op": 1000          // mB moved by one transfer, at least a bucket
 *   },
 *   "furnace": {                 // optional: no section, no furnace of this material
 *     "speed": 1.5,              // cooking speed, 1 for a vanilla furnace
 *     "fuel_multiplier": 1.4,    // items cooked per fuel, 1 for a vanilla furnace
 *     "module_slots": 2          // 0 to 4
 *   },
 *   "central": {                 // optional: no section, no terminal of this material
 *     "inventories": 16,         // inventories it reaches, 1 to 256
 *     "module_slots": 1          // 0 to 4
 *   },
 *   "crafting_table": {          // optional: no section, no crafting table of this material
 *     "recipes": 3,              // recipe modules it holds, 1 to 9
 *     "cooldown_ticks": 20,      // ticks between two crafts, 1 to 1200
 *     "module_slots": 1          // 0 to 4, for the speed modules of the furnaces
 *   },
 *   "furnace_modules": {         // optional: the furnace modules that exist in this material
 *     "speed": {                 // "speed", "efficiency", "duplication" or "lava"
 *       "speed": 1.2,            // optional, multiplies the speed of the furnace
 *       "fuel_multiplier": 0.9,  // optional, multiplies the fuel multiplier of the furnace
 *       "duplication": 0.0,      // optional, 0 to 1: chance to double the result of ores, added up
 *       "lava_capacity": 0       // optional, 0 to 64000 mB: size of the lava tank of the furnace, added up
 *     }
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
        Optional<PipeSpeed> pipe,
        Optional<PipeSpeed> fluidPipe,
        Optional<Furnace> furnace,
        Optional<Central> central,
        Optional<CraftingTable> craftingTable,
        Map<FurnaceModuleType, FurnaceStats> furnaceModules) {
    public static final int MAX_MODULE_SLOTS = 4;
    public static final int MAX_RECIPES = 9;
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
                    ExtraCodecs.POSITIVE_INT.fieldOf("items_per_op").forGetter(PipeSpeed::amountPerOp))
            .apply(instance, PipeSpeed::new));

    /** At least a bucket per transfer: cauldrons and blocks of fluid take nothing less. */
    private static final Codec<PipeSpeed> FLUID_PIPE_CODEC = RecordCodecBuilder.create(instance -> instance.group(
                    ExtraCodecs.POSITIVE_INT.fieldOf("interval_ticks").forGetter(PipeSpeed::intervalTicks),
                    ExtraCodecs.POSITIVE_FLOAT.fieldOf("ticks_per_block").forGetter(PipeSpeed::ticksPerBlock),
                    Codec.intRange(1000, 1_000_000).fieldOf("mb_per_op").forGetter(PipeSpeed::amountPerOp))
            .apply(instance, PipeSpeed::new));

    private static final Codec<FurnaceStats> MODULE_CODEC = RecordCodecBuilder.create(instance -> instance.group(
                    ExtraCodecs.POSITIVE_FLOAT.optionalFieldOf("speed", 1.0F).forGetter(FurnaceStats::speed),
                    ExtraCodecs.POSITIVE_FLOAT
                            .optionalFieldOf("fuel_multiplier", 1.0F)
                            .forGetter(FurnaceStats::fuelMultiplier),
                    Codec.floatRange(0.0F, 1.0F)
                            .optionalFieldOf("duplication", 0.0F)
                            .forGetter(FurnaceStats::duplication),
                    Codec.intRange(0, 64_000)
                            .optionalFieldOf("lava_capacity", 0)
                            .forGetter(FurnaceStats::lavaCapacity))
            .apply(instance, FurnaceStats::new));

    public static final Codec<Material> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                    COLOR_CODEC.fieldOf("color").forGetter(Material::color),
                    ResourceLocation.CODEC.optionalFieldOf("texture").forGetter(Material::texture),
                    Codec.floatRange(0.0F, Float.MAX_VALUE).fieldOf("hardness").forGetter(Material::hardness),
                    Codec.floatRange(0.0F, Float.MAX_VALUE)
                            .optionalFieldOf("blast_resistance")
                            .forGetter(Material::blastResistance),
                    Chest.CODEC.optionalFieldOf("chest").forGetter(Material::chest),
                    PIPE_CODEC.optionalFieldOf("pipe").forGetter(Material::pipe),
                    FLUID_PIPE_CODEC.optionalFieldOf("fluid_pipe").forGetter(Material::fluidPipe),
                    Furnace.CODEC.optionalFieldOf("furnace").forGetter(Material::furnace),
                    Central.CODEC.optionalFieldOf("central").forGetter(Material::central),
                    CraftingTable.CODEC.optionalFieldOf("crafting_table").forGetter(Material::craftingTable),
                    Codec.unboundedMap(FurnaceModuleType.CODEC, MODULE_CODEC)
                            .optionalFieldOf("furnace_modules", Map.of())
                            .forGetter(Material::furnaceModules))
            .apply(instance, Material::new));

    /** Resistance to explosions; defaults to the hardness, as for vanilla blocks built with a single strength. */
    public float explosionResistance() {
        return blastResistance.orElse(hardness);
    }

    public static Optional<Material> resolve(RegistryAccess registries, ResourceKey<Material> key) {
        return registries.registry(REGISTRY).flatMap(registry -> registry.getOptional(key));
    }

    /** Material of an item stack, if it has one that exists in these registries. */
    public static Optional<Material> of(ItemStack stack, HolderLookup.@Nullable Provider registries) {
        var key = stack.get(ModComponents.MATERIAL);
        return key == null || registries == null
                ? Optional.empty()
                : registries
                        .lookup(REGISTRY)
                        .flatMap(materials -> materials.get(key))
                        .map(Holder::value);
    }

    /** Line of the tooltip of a block made of this material. */
    public static Component tooltip(String key, int value) {
        return Component.translatable("tooltip.logimod." + key, value).withStyle(ChatFormatting.GRAY);
    }

    public static Component displayName(ResourceKey<Material> key) {
        var id = key.location();
        return Component.translatableWithFallback("material." + id.getNamespace() + "." + id.getPath(), id.getPath());
    }

    public record Chest(int slots, int moduleSlots, List<ResourceKey<Material>> upgradesFrom) {
        public static final Codec<Chest> CODEC = RecordCodecBuilder.<Chest>create(instance -> instance.group(
                                Codec.intRange(9, 9 * 6 * 64).fieldOf("slots").forGetter(Chest::slots),
                                Codec.intRange(0, MAX_MODULE_SLOTS)
                                        .fieldOf("module_slots")
                                        .forGetter(Chest::moduleSlots),
                                ResourceKey.codec(REGISTRY)
                                        .listOf()
                                        .optionalFieldOf("upgrades_from", List.of())
                                        .forGetter(Chest::upgradesFrom))
                        .apply(instance, Chest::new))
                .validate(chest -> chest.slots() % 9 == 0
                        ? DataResult.success(chest)
                        : DataResult.error(() -> "Chest slots must be a multiple of 9: " + chest.slots()));
    }

    public record Central(int inventories, int moduleSlots) {
        public static final Codec<Central> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                        Codec.intRange(1, 256).fieldOf("inventories").forGetter(Central::inventories),
                        Codec.intRange(0, MAX_MODULE_SLOTS)
                                .fieldOf("module_slots")
                                .forGetter(Central::moduleSlots))
                .apply(instance, Central::new));
    }

    public record CraftingTable(int recipes, int cooldownTicks, int moduleSlots) {
        public static final Codec<CraftingTable> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                        Codec.intRange(1, MAX_RECIPES).fieldOf("recipes").forGetter(CraftingTable::recipes),
                        Codec.intRange(1, 1200).fieldOf("cooldown_ticks").forGetter(CraftingTable::cooldownTicks),
                        Codec.intRange(0, MAX_MODULE_SLOTS)
                                .fieldOf("module_slots")
                                .forGetter(CraftingTable::moduleSlots))
                .apply(instance, CraftingTable::new));
    }

    public record Furnace(float speed, float fuelMultiplier, int moduleSlots) {
        public static final Codec<Furnace> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                        ExtraCodecs.POSITIVE_FLOAT.fieldOf("speed").forGetter(Furnace::speed),
                        ExtraCodecs.POSITIVE_FLOAT.fieldOf("fuel_multiplier").forGetter(Furnace::fuelMultiplier),
                        Codec.intRange(0, MAX_MODULE_SLOTS)
                                .fieldOf("module_slots")
                                .forGetter(Furnace::moduleSlots))
                .apply(instance, Furnace::new));
    }
}
