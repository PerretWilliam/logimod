package fr.perret.logimod.registry;

import fr.perret.logimod.LogiMod;
import fr.perret.logimod.chest.ChestMenu;
import fr.perret.logimod.chest.ChestPages;
import fr.perret.logimod.furnace.FurnaceMenu;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.stream.IntStream;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;

public final class ModMenus {
    /** One menu type per grid size, like vanilla chests: the client needs it to place the slots. Wide grids come last. */
    public static final List<MenuType<ChestMenu>> CHESTS = IntStream.of(ChestPages.COLUMNS, ChestPages.WIDE_COLUMNS)
            .boxed()
            .flatMap(columns -> IntStream.rangeClosed(1, ChestPages.MAX_ROWS)
                    .mapToObj(rows -> new MenuType<>(
                            (containerId, inventory) -> ChestMenu.client(columns, rows, containerId, inventory),
                            FeatureFlags.VANILLA_SET)))
            .toList();

    public static final MenuType<FurnaceMenu> FURNACE = new MenuType<>(FurnaceMenu::client, FeatureFlags.VANILLA_SET);

    private ModMenus() {}

    public static MenuType<ChestMenu> chest(int columns, int rows) {
        return CHESTS.get((columns == ChestPages.COLUMNS ? 0 : ChestPages.MAX_ROWS) + rows - 1);
    }

    public static void register(BiConsumer<ResourceLocation, MenuType<?>> registry) {
        for (int rows = 1; rows <= ChestPages.MAX_ROWS; rows++) {
            registry.accept(LogiMod.id("chest_" + rows), chest(ChestPages.COLUMNS, rows));
            registry.accept(LogiMod.id("wide_chest_" + rows), chest(ChestPages.WIDE_COLUMNS, rows));
        }
        registry.accept(LogiMod.id("furnace"), FURNACE);
    }
}
