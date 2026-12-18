package fr.perret.logimod.chest.client;

import com.mojang.blaze3d.platform.NativeImage;
import fr.perret.logimod.material.client.MaterialTextures;

/**
 * Chest textures, in the vanilla chest layout (64x64): each face is cut from the block of the material, its edges
 * shaded, the inside drawn dark.
 */
final class ChestTextures {
    static final MaterialTextures TEXTURES = new MaterialTextures("chest", "", 64, 64, ChestTextures::draw);

    private static final float INSIDE = 0.3F;

    private ChestTextures() {}

    /** Same layout as the vanilla chest: lid (14x5x14) at 0,0, body (14x10x14) at 0,19, lock (2x4x1) at 0,0. */
    private static void draw(MaterialTextures.Block block, NativeImage chest) {
        box(block, chest, 0, 0, 14, 5, 14, Face.INSIDE, Face.OUTSIDE);
        box(block, chest, 0, 19, 14, 10, 14, Face.OUTSIDE, Face.INSIDE);
        // Lock: the block, brighter, without frame.
        for (int x = 0; x < 6; x++) {
            for (int y = 0; y < 5; y++) {
                boolean used = (y == 0 && x >= 1 && x < 5) || y >= 1;
                if (used) {
                    chest.setPixelRGBA(x, y, MaterialTextures.scale(block.pixel(x, y), 1.3F));
                }
            }
        }
    }

    private enum Face {
        OUTSIDE,
        INSIDE
    }

    /**
     * Vanilla cube layout: first row the bottom then the top face ({@code d x d}), second row the four sides; the
     * front is the fourth.
     */
    private static void box(
            MaterialTextures.Block block, NativeImage chest, int u, int v, int w, int h, int d, Face bottom, Face top) {
        face(block, chest, u + d, v, w, d, bottom);
        face(block, chest, u + d + w, v, w, d, top);
        face(block, chest, u, v + d, d, h, Face.OUTSIDE);
        face(block, chest, u + d, v + d, w, h, Face.OUTSIDE);
        face(block, chest, u + d + w, v + d, d, h, Face.OUTSIDE);
        face(block, chest, u + 2 * d + w, v + d, w, h, Face.OUTSIDE);
    }

    private static void face(MaterialTextures.Block block, NativeImage chest, int u, int v, int w, int h, Face face) {
        for (int x = 0; x < w; x++) {
            for (int y = 0; y < h; y++) {
                // Centered crop of the block: a 14-pixel face uses the 14 middle pixels of a 16-pixel block.
                int blockX = x + (16 - w) / 2;
                int blockY = y + (16 - h) / 2;
                boolean edge = x == 0 || y == 0 || x == w - 1 || y == h - 1;
                boolean wallTop = x == 1 || y == 1 || x == w - 2 || y == h - 2;
                int color;
                if (edge) {
                    color = block.edge(blockX, blockY);
                } else {
                    color = MaterialTextures.scale(
                            block.pixel(blockX, blockY), face == Face.INSIDE && !wallTop ? INSIDE : 1.0F);
                }
                chest.setPixelRGBA(u + x, v + y, color);
            }
        }
    }
}
