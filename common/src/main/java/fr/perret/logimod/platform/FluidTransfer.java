package fr.perret.logimod.platform;

import java.util.ServiceLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.material.Fluid;

/**
 * Access to the tanks of any mod and to vanilla cauldrons, through the API of the loader: fluid handler capability on
 * NeoForge, Transfer API on Fabric. Amounts are in mB, 1000 per bucket.
 *
 * <p>Callers must check that the positions are loaded: a lookup in an unloaded chunk would load it.
 */
// ponytail: plain fluids only, those carrying data components are ignored; pass the variant along if a mod needs it.
public interface FluidTransfer {
    FluidTransfer INSTANCE = ServiceLoader.load(FluidTransfer.class, FluidTransfer.class.getClassLoader())
            .findFirst()
            .orElseThrow(() -> new IllegalStateException("No FluidTransfer implementation for this loader"));

    /** Whether the block exposes a tank on this side, even empty or full. */
    boolean hasTank(ServerLevel level, BlockPos pos, Direction side);

    /** The fluid that can be taken from this side, or {@code Fluids.EMPTY}. */
    Fluid peek(ServerLevel level, BlockPos pos, Direction side);

    /** @return the amount taken, at most {@code amount} */
    int extract(ServerLevel level, BlockPos pos, Direction side, Fluid fluid, int amount);

    /** @return the amount accepted, at most {@code amount} */
    int insert(ServerLevel level, BlockPos pos, Direction side, Fluid fluid, int amount);
}
