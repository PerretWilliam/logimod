package fr.perret.logimod.material.client;

import fr.perret.logimod.material.Material;
import fr.perret.logimod.material.MaterialTestBlockEntity;
import fr.perret.logimod.registry.ModComponents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** Tints blocks and items with their material color. Registered by each loader's client entry point. */
public final class MaterialColors {
    private static final int OPAQUE = 0xFF000000;

    private MaterialColors() {}

    public static int block(
            BlockState state, @Nullable BlockAndTintGetter level, @Nullable BlockPos pos, int tintIndex) {
        if (level != null && pos != null && level.getBlockEntity(pos) instanceof MaterialTestBlockEntity blockEntity) {
            return OPAQUE | blockEntity.color();
        }
        return OPAQUE | MaterialTestBlockEntity.DEFAULT_COLOR;
    }

    public static int item(ItemStack stack, int tintIndex) {
        var key = stack.get(ModComponents.MATERIAL);
        var level = Minecraft.getInstance().level;
        if (key == null || level == null) {
            return OPAQUE | MaterialTestBlockEntity.DEFAULT_COLOR;
        }
        return OPAQUE
                | Material.resolve(level.registryAccess(), key)
                        .map(Material::color)
                        .orElse(MaterialTestBlockEntity.DEFAULT_COLOR);
    }
}
