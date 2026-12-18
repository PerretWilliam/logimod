package fr.perret.logimod.fabric.platform;

import fr.perret.logimod.platform.client.FluidLook;
import net.fabricmc.fabric.api.transfer.v1.client.fluid.FluidVariantRendering;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.material.Fluid;

public final class FabricFluidLook implements FluidLook {
    @Override
    public TextureAtlasSprite sprite(BlockAndTintGetter level, BlockPos pos, Fluid fluid) {
        var sprite = FluidVariantRendering.getSprite(FluidVariant.of(fluid));
        return sprite != null
                ? sprite
                : Minecraft.getInstance()
                        .getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
                        .apply(MissingTextureAtlasSprite.getLocation());
    }

    @Override
    public int color(BlockAndTintGetter level, BlockPos pos, Fluid fluid) {
        return FluidVariantRendering.getColor(FluidVariant.of(fluid), level, pos);
    }
}
