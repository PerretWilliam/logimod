package fr.perret.logimod.neoforge.platform;

import fr.perret.logimod.furnace.FurnaceBlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/** The lava tank of a furnace: only accepts lava, and gives nothing back. */
public record LavaTankHandler(FurnaceBlockEntity furnace) implements IFluidHandler {
    @Override
    public int getTanks() {
        return 1;
    }

    @Override
    public FluidStack getFluidInTank(int tank) {
        return furnace.lava() == 0 ? FluidStack.EMPTY : new FluidStack(Fluids.LAVA, furnace.lava());
    }

    @Override
    public int getTankCapacity(int tank) {
        return furnace.lavaCapacity();
    }

    @Override
    public boolean isFluidValid(int tank, FluidStack stack) {
        return stack.is(Fluids.LAVA);
    }

    @Override
    public int fill(FluidStack stack, FluidAction action) {
        if (!stack.is(Fluids.LAVA)) {
            return 0;
        }
        int accepted = Math.min(stack.getAmount(), furnace.lavaRoom());
        if (action.execute() && accepted > 0) {
            furnace.setLava(furnace.lava() + accepted);
        }
        return accepted;
    }

    @Override
    public FluidStack drain(FluidStack stack, FluidAction action) {
        return FluidStack.EMPTY;
    }

    @Override
    public FluidStack drain(int maxDrain, FluidAction action) {
        return FluidStack.EMPTY;
    }
}
