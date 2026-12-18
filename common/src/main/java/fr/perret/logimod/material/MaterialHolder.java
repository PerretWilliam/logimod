package fr.perret.logimod.material;

import java.util.Optional;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/** Implemented by the block entities made of a material. */
public interface MaterialHolder {
    @Nullable
    ResourceKey<Material> materialKey();

    @Nullable
    Level getLevel();

    default Optional<Material> material() {
        Level level = getLevel();
        ResourceKey<Material> key = materialKey();
        return level == null || key == null ? Optional.empty() : Material.resolve(level.registryAccess(), key);
    }

    default int color() {
        return material().map(Material::color).orElse(Material.DEFAULT_COLOR);
    }
}
