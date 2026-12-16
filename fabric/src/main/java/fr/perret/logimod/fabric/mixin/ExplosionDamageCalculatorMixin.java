package fr.perret.logimod.fabric.mixin;

import fr.perret.logimod.chest.ChestBlock;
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

/** Vanilla reads the explosion resistance from the block alone; chests read it from their material. */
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
        if (state.getBlock() instanceof ChestBlock chest) {
            result.setReturnValue(Optional.of(chest.getExplosionResistance(state, level, pos, explosion)));
        }
    }
}
