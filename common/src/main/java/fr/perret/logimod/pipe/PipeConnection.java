package fr.perret.logimod.pipe;

import java.util.Locale;
import net.minecraft.util.StringRepresentable;

/** What a face of a placed pipe is connected to: its {@link FaceMode} applied to the actual neighbor. */
public enum PipeConnection implements StringRepresentable {
    NONE,
    PIPE,
    INPUT,
    OUTPUT;

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }
}
