package fr.perret.logimod.fabric.platform;

import fr.perret.logimod.furnace.FurnaceBlockEntity;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.StoragePreconditions;
import net.fabricmc.fabric.api.transfer.v1.storage.base.InsertionOnlyStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.fabricmc.fabric.api.transfer.v1.transaction.base.SnapshotParticipant;
import net.minecraft.world.level.material.Fluids;

/** The lava tank of a furnace: only accepts lava, and gives nothing back. All its state is in the furnace. */
public final class LavaTankStorage extends SnapshotParticipant<Integer> implements InsertionOnlyStorage<FluidVariant> {
    private final FurnaceBlockEntity furnace;

    public LavaTankStorage(FurnaceBlockEntity furnace) {
        this.furnace = furnace;
    }

    @Override
    public long insert(FluidVariant resource, long maxAmount, TransactionContext transaction) {
        StoragePreconditions.notBlankNotNegative(resource, maxAmount);
        int accepted = resource.isOf(Fluids.LAVA)
                ? (int) Math.min(maxAmount / FabricFluidTransfer.DROPLETS_PER_MB, furnace.lavaRoom())
                : 0;
        if (accepted > 0) {
            updateSnapshots(transaction);
            furnace.setLava(furnace.lava() + accepted);
        }
        return accepted * FabricFluidTransfer.DROPLETS_PER_MB;
    }

    @Override
    protected Integer createSnapshot() {
        return furnace.lava();
    }

    @Override
    protected void readSnapshot(Integer snapshot) {
        furnace.setLava(snapshot);
    }
}
