package fr.perret.logimod.material;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.perret.logimod.registry.ModComponents;
import fr.perret.logimod.registry.ModRecipes;
import java.util.List;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapedRecipePattern;
import net.minecraft.world.level.Level;

/**
 * A shaped recipe that improves an item: the ingredients that are the same item as the result must be made of one of the
 * {@code from} materials. Vanilla ingredients only look at the item, which all the tiers share.
 *
 * <p>Same JSON as {@code minecraft:crafting_shaped}, with {@code "from": ["logimod:iron"]}.
 */
// ponytail: the recipe book may still fill the grid with another tier, which then crafts nothing.
public final class TierRecipe extends ShapedRecipe {
    /** The one of the parent is not accessible. */
    private final ShapedRecipePattern pattern;

    private final List<ResourceKey<Material>> from;

    public TierRecipe(
            String group,
            CraftingBookCategory category,
            ShapedRecipePattern pattern,
            ItemStack result,
            boolean showNotification,
            List<ResourceKey<Material>> from) {
        super(group, category, pattern, result, showNotification);
        this.pattern = pattern;
        this.from = List.copyOf(from);
    }

    public List<ResourceKey<Material>> from() {
        return from;
    }

    private ItemStack result() {
        return getResultItem(RegistryAccess.EMPTY);
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        return super.matches(input, level)
                && input.items().stream()
                        .filter(stack -> stack.is(result().getItem()))
                        .allMatch(stack -> {
                            var material = stack.get(ModComponents.MATERIAL);
                            return material != null && from.contains(material);
                        });
    }

    /** Shows the previous tier in the recipe book and the guide, instead of an item without material. */
    @Override
    public NonNullList<Ingredient> getIngredients() {
        Ingredient anyTier = Ingredient.of(result().getItem());
        Ingredient previousTier = Ingredient.of(from.stream().map(material -> {
            ItemStack stack = new ItemStack(result().getItem());
            stack.set(ModComponents.MATERIAL, material);
            return stack;
        }));
        NonNullList<Ingredient> ingredients = NonNullList.create();
        super.getIngredients()
                .forEach(ingredient -> ingredients.add(ingredient.equals(anyTier) ? previousTier : ingredient));
        return ingredients;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipes.TIER;
    }

    public static final class Serializer implements RecipeSerializer<TierRecipe> {
        private static final MapCodec<TierRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                        Codec.STRING.optionalFieldOf("group", "").forGetter(TierRecipe::getGroup),
                        CraftingBookCategory.CODEC
                                .optionalFieldOf("category", CraftingBookCategory.MISC)
                                .forGetter(TierRecipe::category),
                        ShapedRecipePattern.MAP_CODEC.forGetter(recipe -> recipe.pattern),
                        ItemStack.STRICT_CODEC.fieldOf("result").forGetter(TierRecipe::result),
                        Codec.BOOL.optionalFieldOf("show_notification", true).forGetter(TierRecipe::showNotification),
                        ExtraCodecs.nonEmptyList(
                                        ResourceKey.codec(Material.REGISTRY).listOf())
                                .fieldOf("from")
                                .forGetter(TierRecipe::from))
                .apply(instance, TierRecipe::new));
        private static final StreamCodec<RegistryFriendlyByteBuf, TierRecipe> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8,
                TierRecipe::getGroup,
                CraftingBookCategory.STREAM_CODEC,
                TierRecipe::category,
                ShapedRecipePattern.STREAM_CODEC,
                recipe -> recipe.pattern,
                ItemStack.STREAM_CODEC,
                TierRecipe::result,
                ByteBufCodecs.BOOL,
                TierRecipe::showNotification,
                ResourceKey.streamCodec(Material.REGISTRY).apply(ByteBufCodecs.list()),
                TierRecipe::from,
                TierRecipe::new);

        @Override
        public MapCodec<TierRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, TierRecipe> streamCodec() {
            return STREAM_CODEC;
        }
    }
}
