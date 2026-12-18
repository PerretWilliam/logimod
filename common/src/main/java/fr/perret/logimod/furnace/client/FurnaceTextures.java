package fr.perret.logimod.furnace.client;

import com.mojang.blaze3d.platform.NativeImage;
import fr.perret.logimod.material.client.MaterialTextures;
import java.io.IOException;
import net.minecraft.resources.ResourceLocation;

/**
 * Furnace textures, 48x16: front, side then top. Built from the block of the material, with the two openings of the
 * vanilla furnace front cut into the front face.
 */
final class FurnaceTextures {
    static final MaterialTextures UNLIT =
            new MaterialTextures("furnace", "", 48, 16, (block, target) -> draw(block, target, "block/furnace_front"));
    static final MaterialTextures LIT = new MaterialTextures(
            "furnace", "_lit", 48, 16, (block, target) -> draw(block, target, "block/furnace_front_on"));

    private FurnaceTextures() {}

    private static void draw(MaterialTextures.Block block, NativeImage target, String front) throws IOException {
        try (NativeImage vanilla = MaterialTextures.read(ResourceLocation.withDefaultNamespace(front))) {
            for (int x = 0; x < 16; x++) {
                for (int y = 0; y < 16; y++) {
                    boolean border = x == 0 || y == 0 || x == 15 || y == 15;
                    int pixel = border ? block.edge(x, y) : block.pixel(x, y);
                    target.setPixelRGBA(16 + x, y, pixel);
                    target.setPixelRGBA(32 + x, y, pixel);
                    target.setPixelRGBA(
                            x,
                            y,
                            isOpening(x, y)
                                    ? MaterialTextures.sample(vanilla, x, y)
                                    : isRim(x, y) ? block.edge(x, y) : pixel);
                }
            }
        }
    }

    /** The vent (rows 3 to 6) and the mouth (rows 11 to 15) of the vanilla furnace, with their upper corners cut. */
    private static boolean isOpening(int x, int y) {
        boolean topRow = y == 3 || y == 11;
        boolean row = y >= 3 && y <= 6 || y >= 11 && y <= 15;
        return row && (topRow ? x >= 4 && x <= 11 : x >= 3 && x <= 12);
    }

    /** Frames the openings, which would otherwise disappear on a dark block. */
    private static boolean isRim(int x, int y) {
        return isOpening(x - 1, y) || isOpening(x + 1, y) || isOpening(x, y - 1) || isOpening(x, y + 1);
    }
}
