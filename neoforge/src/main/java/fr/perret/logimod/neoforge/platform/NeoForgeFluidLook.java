package fr.perret.logimod.neoforge.platform;

import fr.perret.logimod.platform.client.FluidLook;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;

public final class NeoForgeFluidLook implements FluidLook {
    @Override
    public TextureAtlasSprite sprite(BlockAndTintGetter level, BlockPos pos, Fluid fluid) {
        var texture = IClientFluidTypeExtensions.of(fluid).getStillTexture(fluid.defaultFluidState(), level, pos);
        return Minecraft.getInstance()
                .getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
                .apply(texture);
    }

    @Override
    public int color(BlockAndTintGetter level, BlockPos pos, Fluid fluid) {
        return IClientFluidTypeExtensions.of(fluid).getTintColor(fluid.defaultFluidState(), level, pos);
    }
}
