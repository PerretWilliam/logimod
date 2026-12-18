package fr.perret.logimod.module;

import java.util.function.IntSupplier;
import java.util.function.Predicate;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * A slot of the module column, on the right of the screen. Menus always add the maximum number of slots, because the
 * client creates them before it knows the material: the ones past {@code activeSlots} are hidden.
 */
public class ModuleSlot extends Slot {
    public static final int X = 176;
    public static final int Y = 18;

    private final IntSupplier activeSlots;
    private final Predicate<ItemStack> accepted;

    public ModuleSlot(Container container, int slot, IntSupplier activeSlots, Predicate<ItemStack> accepted) {
        super(container, slot, X, Y + slot * 18);
        this.activeSlots = activeSlots;
        this.accepted = accepted;
    }

    @Override
    public boolean isActive() {
        return getContainerSlot() < activeSlots.getAsInt();
    }

    @Override
    public boolean mayPlace(ItemStack stack) {
        return isActive() && accepted.test(stack);
    }

    @Override
    public int getMaxStackSize() {
        return 1;
    }
}
