package fr.perret.logimod.furnace;

import fr.perret.logimod.material.Material;
import fr.perret.logimod.module.ModuleSlot;
import fr.perret.logimod.registry.ModMenus;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractFurnaceMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.RecipeBookType;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;

/** The vanilla furnace menu, recipe book included, followed by the module slots. */
public class FurnaceMenu extends AbstractFurnaceMenu {
    // Indices of the info data; speed, fuel and duplication are percentages.
    static final int MODULE_SLOTS = 0;
    static final int SPEED = 1;
    static final int FUEL = 2;
    static final int DUPLICATION = 3;
    static final int LAVA = 4;
    static final int LAVA_CAPACITY = 5;
    static final int INFO_COUNT = 6;

    /** In mB: amounts are synced as shorts, too small for mB. */
    static final int LAVA_UNIT = 10;

    /** Vanilla adds 3 furnace slots then the 36 of the player. */
    private static final int PLAYER_START = SLOT_COUNT;

    public static final int MODULE_START = PLAYER_START + Inventory.INVENTORY_SIZE;

    private final ContainerData info;

    FurnaceMenu(
            int containerId,
            Inventory inventory,
            Container container,
            ContainerData data,
            Container modules,
            ContainerData info) {
        super(ModMenus.FURNACE, RecipeType.SMELTING, RecipeBookType.FURNACE, containerId, inventory, container, data);
        this.info = info;
        for (int i = 0; i < Material.MAX_MODULE_SLOTS; i++) {
            addSlot(new ModuleSlot(
                    modules,
                    i,
                    this::moduleSlots,
                    stack -> FurnaceModuleItem.effect(stack, level.registryAccess())
                            .isPresent()));
        }
        addDataSlots(info);
    }

    public static FurnaceMenu client(int containerId, Inventory inventory) {
        return new FurnaceMenu(
                containerId,
                inventory,
                new SimpleContainer(SLOT_COUNT),
                new SimpleContainerData(DATA_COUNT),
                new SimpleContainer(Material.MAX_MODULE_SLOTS),
                new SimpleContainerData(INFO_COUNT));
    }

    public int moduleSlots() {
        return info.get(MODULE_SLOTS);
    }

    public FurnaceStats stats() {
        return new FurnaceStats(
                info.get(SPEED) / 100.0F,
                info.get(FUEL) / 100.0F,
                info.get(DUPLICATION) / 100.0F,
                info.get(LAVA_CAPACITY) * LAVA_UNIT);
    }

    /** Lava in the tank, in mB. */
    public int lava() {
        return info.get(LAVA) * LAVA_UNIT;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        ItemStack stack = slot.getItem();
        boolean fromModules = index >= MODULE_START;
        if (!fromModules && (index < PLAYER_START || !(stack.getItem() instanceof FurnaceModuleItem))) {
            return super.quickMoveStack(player, index);
        }
        ItemStack original = stack.copy();
        boolean moved = fromModules
                ? moveItemStackTo(stack, PLAYER_START, MODULE_START, true)
                : moveItemStackTo(stack, MODULE_START, slots.size(), false);
        if (!moved) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return original;
    }
}
