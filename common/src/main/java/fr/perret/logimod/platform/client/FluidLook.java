package fr.perret.logimod.platform.client;

import java.util.ServiceLoader;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.material.Fluid;

/** How the fluids of any mod look: each loader has its own registry. */
public interface FluidLook {
    FluidLook INSTANCE = ServiceLoader.load(FluidLook.class, FluidLook.class.getClassLoader())
            .findFirst()
            .orElseThrow(() -> new IllegalStateException("No FluidLook implementation for this loader"));

    /** The still texture, on the block atlas. */
    TextureAtlasSprite sprite(BlockAndTintGetter level, BlockPos pos, Fluid fluid);

    /** RGB tint of the texture at this position. */
    int color(BlockAndTintGetter level, BlockPos pos, Fluid fluid);
}
