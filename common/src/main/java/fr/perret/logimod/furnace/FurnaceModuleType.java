package fr.perret.logimod.furnace;

import com.mojang.serialization.Codec;
import java.util.Locale;
import net.minecraft.util.StringRepresentable;

/** Each type is an item; its effect in a given material comes from the {@code furnace_modules} of that material. */
public enum FurnaceModuleType implements StringRepresentable {
    SPEED,
    EFFICIENCY,
    DUPLICATION,
    LAVA;

    public static final Codec<FurnaceModuleType> CODEC = StringRepresentable.fromEnum(FurnaceModuleType::values);

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }
}
