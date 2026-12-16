package fr.perret.logimod;

import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class LogiMod {
    public static final String MOD_ID = "logimod";
    public static final Logger LOG = LoggerFactory.getLogger("LogiMod");

    private LogiMod() {}

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
