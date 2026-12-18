package fr.perret.logimod.material;

import fr.perret.logimod.registry.ModComponents;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.state.BlockState;

/** A block whose strength comes from the material stored in its {@link MaterialHolder} block entity. */
public abstract class MaterialBlock extends BaseEntityBlock {
    protected MaterialBlock(Properties properties) {
        super(properties);
    }

    private static Optional<Material> material(BlockGetter level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof MaterialHolder holder ? holder.material() : Optional.empty();
    }

    /** Same formula as vanilla, with the hardness of the material instead of the one of the block. */
    @Override
    protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        float hardness = material(level, pos).map(Material::hardness).orElse(defaultDestroyTime());
        if (hardness == 0.0F) {
            return 1.0F;
        }
        int divider = player.hasCorrectToolForDrops(state) ? 30 : 100;
        return player.getDestroySpeed(state) / hardness / divider;
    }

    /**
     * Explosion resistance of the material. Overrides {@code IBlockExtension#getExplosionResistance} on NeoForge (same
     * signature, so no {@code @Override} in common code); called by a mixin on Fabric.
     */
    public float getExplosionResistance(BlockState state, BlockGetter level, BlockPos pos, Explosion explosion) {
        return material(level, pos).map(Material::explosionResistance).orElse(getExplosionResistance());
    }

    /** The picked item keeps the material. */
    @Override
    public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state) {
        ItemStack stack = super.getCloneItemStack(level, pos, state);
        if (level.getBlockEntity(pos) instanceof MaterialHolder holder) {
            stack.set(ModComponents.MATERIAL, holder.materialKey());
        }
        return stack;
    }
}
