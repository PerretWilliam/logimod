package fr.perret.logimod.fabric.mixin;

import fr.perret.logimod.material.MaterialBlock;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Vanilla reads the explosion resistance from the block alone; ours read it from their material. */
@Mixin(ExplosionDamageCalculator.class)
abstract class ExplosionDamageCalculatorMixin {
    @Inject(method = "getBlockExplosionResistance", at = @At("RETURN"), cancellable = true)
    private void logimod$materialResistance(
            Explosion explosion,
            BlockGetter level,
            BlockPos pos,
            BlockState state,
            FluidState fluid,
            CallbackInfoReturnable<Optional<Float>> result) {
        if (state.getBlock() instanceof MaterialBlock block) {
            result.setReturnValue(Optional.of(block.getExplosionResistance(state, level, pos, explosion)));
        }
    }
}
