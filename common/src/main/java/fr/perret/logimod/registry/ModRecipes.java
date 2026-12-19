package fr.perret.logimod.registry;

import fr.perret.logimod.LogiMod;
import fr.perret.logimod.material.TierRecipe;
import java.util.function.BiConsumer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.RecipeSerializer;

public final class ModRecipes {
    public static final RecipeSerializer<TierRecipe> TIER = new TierRecipe.Serializer();

    private ModRecipes() {}

    public static void register(BiConsumer<ResourceLocation, RecipeSerializer<?>> registry) {
        registry.accept(LogiMod.id("crafting_tier"), TIER);
    }
}
