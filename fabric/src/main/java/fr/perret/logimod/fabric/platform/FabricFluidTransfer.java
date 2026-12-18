package fr.perret.logimod.fabric.platform;

import fr.perret.logimod.platform.FluidTransfer;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageUtil;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.jetbrains.annotations.Nullable;

/** Converts mB to droplets: nothing else in the mod knows about them. */
public final class FabricFluidTransfer implements FluidTransfer {
    public static final long DROPLETS_PER_MB = FluidConstants.BUCKET / 1000;

    @FunctionalInterface
    private interface Operation {
        long run(long droplets, TransactionContext transaction);
    }

    private static @Nullable Storage<FluidVariant> find(ServerLevel level, BlockPos pos, Direction side) {
        return FluidStorage.SIDED.find(level, pos, side);
    }

    /**
     * Runs the operation for a whole number of mB. A tank may hold a fraction of one, and a cauldron moves thirds of a
     * bucket: tries again with the rounded amount, and gives up if the tank does not take it exactly.
     */
    private static int move(int amount, boolean simulate, Operation operation) {
        long droplets = amount * DROPLETS_PER_MB;
        for (int attempt = 0; attempt < 2 && droplets > 0; attempt++) {
            try (Transaction transaction = Transaction.openOuter()) {
                long moved = operation.run(droplets, transaction);
                if (moved % DROPLETS_PER_MB == 0) {
                    if (!simulate) {
                        transaction.commit();
                    }
                    return (int) (moved / DROPLETS_PER_MB);
                }
                droplets = moved - moved % DROPLETS_PER_MB;
            }
        }
        return 0;
    }

    @Override
    public boolean hasTank(ServerLevel level, BlockPos pos, Direction side) {
        return find(level, pos, side) != null;
    }

    @Override
    public Fluid peek(ServerLevel level, BlockPos pos, Direction side) {
        Storage<FluidVariant> tank = find(level, pos, side);
        FluidVariant variant = StorageUtil.findExtractableResource(tank, null);
        boolean available = variant != null
                && !variant.hasComponents()
                && move(1000, true, (droplets, transaction) -> tank.extract(variant, droplets, transaction)) > 0;
        return available ? variant.getFluid() : Fluids.EMPTY;
    }

    @Override
    public int extract(ServerLevel level, BlockPos pos, Direction side, Fluid fluid, int amount) {
        Storage<FluidVariant> tank = find(level, pos, side);
        return tank == null
                ? 0
                : move(
                        amount,
                        false,
                        (droplets, transaction) -> tank.extract(FluidVariant.of(fluid), droplets, transaction));
    }

    @Override
    public int insert(ServerLevel level, BlockPos pos, Direction side, Fluid fluid, int amount) {
        Storage<FluidVariant> tank = find(level, pos, side);
        return tank == null
                ? 0
                : move(
                        amount,
                        false,
                        (droplets, transaction) -> tank.insert(FluidVariant.of(fluid), droplets, transaction));
    }
}
