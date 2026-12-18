package fr.perret.logimod.pipe.client;

import fr.perret.logimod.material.Material;
import fr.perret.logimod.material.MaterialHolder;
import fr.perret.logimod.registry.ModComponents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** Tints the static pipe models with the color of their material. */
public final class PipeColors {
    private PipeColors() {}

    public static int block(
            BlockState state, @Nullable BlockAndTintGetter level, @Nullable BlockPos pos, int tintIndex) {
        return level != null && pos != null && level.getBlockEntity(pos) instanceof MaterialHolder holder
                ? holder.color()
                : Material.DEFAULT_COLOR;
    }

    public static int item(ItemStack stack, int tintIndex) {
        var level = Minecraft.getInstance().level;
        var material = stack.get(ModComponents.MATERIAL);
        int color = level == null || material == null
                ? Material.DEFAULT_COLOR
                : Material.resolve(level.registryAccess(), material)
                        .map(Material::color)
                        .orElse(Material.DEFAULT_COLOR);
        return 0xFF000000 | color;
    }
}
