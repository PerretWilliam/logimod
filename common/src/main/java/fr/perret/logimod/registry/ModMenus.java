package fr.perret.logimod.registry;

import fr.perret.logimod.LogiMod;
import fr.perret.logimod.central.CentralMenu;
import fr.perret.logimod.chest.ChestMenu;
import fr.perret.logimod.chest.ChestRows;
import fr.perret.logimod.crafting.CraftingTableMenu;
import fr.perret.logimod.crafting.RecipeModuleMenu;
import fr.perret.logimod.furnace.FurnaceMenu;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.stream.IntStream;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;

public final class ModMenus {
    /**
     * One menu type per row count, like vanilla chests, and a last one with a scroll bar: the client needs to know the
     * layout of the screen before it receives any data.
     */
    public static final List<MenuType<ChestMenu>> CHESTS = IntStream.rangeClosed(1, ChestRows.MAX_VISIBLE + 1)
            .mapToObj(type -> new MenuType<>(
                    (containerId, inventory) -> ChestMenu.client(
                            Math.min(type, ChestRows.MAX_VISIBLE),
                            type > ChestRows.MAX_VISIBLE,
                            containerId,
                            inventory),
                    FeatureFlags.VANILLA_SET))
            .toList();

    public static final MenuType<FurnaceMenu> FURNACE = new MenuType<>(FurnaceMenu::client, FeatureFlags.VANILLA_SET);

    public static final MenuType<CentralMenu> CENTRAL = new MenuType<>(CentralMenu::client, FeatureFlags.VANILLA_SET);

    public static final MenuType<CraftingTableMenu> CRAFTING_TABLE =
            new MenuType<>(CraftingTableMenu::client, FeatureFlags.VANILLA_SET);

    public static final MenuType<RecipeModuleMenu> RECIPE_MODULE =
            new MenuType<>(RecipeModuleMenu::client, FeatureFlags.VANILLA_SET);

    private ModMenus() {}

    public static MenuType<ChestMenu> chest(int rows, boolean scrolls) {
        return CHESTS.get(scrolls ? ChestRows.MAX_VISIBLE : rows - 1);
    }

    public static void register(BiConsumer<ResourceLocation, MenuType<?>> registry) {
        for (int rows = 1; rows <= ChestRows.MAX_VISIBLE; rows++) {
            registry.accept(LogiMod.id("chest_" + rows), chest(rows, false));
        }
        registry.accept(LogiMod.id("scrolling_chest"), chest(ChestRows.MAX_VISIBLE, true));
        registry.accept(LogiMod.id("furnace"), FURNACE);
        registry.accept(LogiMod.id("central"), CENTRAL);
        registry.accept(LogiMod.id("crafting_table"), CRAFTING_TABLE);
        registry.accept(LogiMod.id("recipe_module"), RECIPE_MODULE);
    }
}
