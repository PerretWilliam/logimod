package fr.perret.logimod.neoforge.platform;

import fr.perret.logimod.platform.FluidTransfer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import org.jetbrains.annotations.Nullable;

public final class NeoForgeFluidTransfer implements FluidTransfer {
    private static @Nullable IFluidHandler find(ServerLevel level, BlockPos pos, Direction side) {
        return level.getCapability(Capabilities.FluidHandler.BLOCK, pos, side);
    }

    @Override
    public boolean hasTank(ServerLevel level, BlockPos pos, Direction side) {
        return find(level, pos, side) != null;
    }

    @Override
    public Fluid peek(ServerLevel level, BlockPos pos, Direction side) {
        IFluidHandler tank = find(level, pos, side);
        FluidStack stack = tank == null ? FluidStack.EMPTY : tank.drain(Integer.MAX_VALUE, FluidAction.SIMULATE);
        return stack.isComponentsPatchEmpty() ? stack.getFluid() : Fluids.EMPTY;
    }

    @Override
    public int extract(ServerLevel level, BlockPos pos, Direction side, Fluid fluid, int amount) {
        IFluidHandler tank = find(level, pos, side);
        return tank == null
                ? 0
                : tank.drain(new FluidStack(fluid, amount), FluidAction.EXECUTE).getAmount();
    }

    @Override
    public int insert(ServerLevel level, BlockPos pos, Direction side, Fluid fluid, int amount) {
        IFluidHandler tank = find(level, pos, side);
        return tank == null ? 0 : tank.fill(new FluidStack(fluid, amount), FluidAction.EXECUTE);
    }
}
