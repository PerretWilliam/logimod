package fr.perret.logimod.chest.client;

import com.mojang.blaze3d.platform.NativeImage;
import fr.perret.logimod.material.client.MaterialTextures;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.world.level.block.state.properties.ChestType;

/**
 * Chest textures, in the vanilla chest layout (64x64): each face is cut from the block of the material, its edges
 * shaded, the inside drawn dark.
 */
final class ChestTextures {
    private static final Map<ChestType, MaterialTextures> TEXTURES = new EnumMap<>(ChestType.class);

    static {
        for (ChestType type : ChestType.values()) {
            TEXTURES.put(
                    type,
                    new MaterialTextures("chest", suffix(type), 64, 64, (block, chest) -> draw(block, chest, type)));
        }
    }

    private static final float INSIDE = 0.3F;

    private ChestTextures() {}

    /** Ends the file name of the textures of each half. */
    static String suffix(ChestType type) {
        return type == ChestType.SINGLE ? "" : "_" + type.getSerializedName();
    }

    static MaterialTextures of(ChestType type) {
        return TEXTURES.get(type);
    }

    static void clear() {
        TEXTURES.values().forEach(MaterialTextures::clear);
    }

    /** Same layout as the vanilla chest: lid (14x5x14) at 0,0, body (14x10x14) at 0,19, lock (2x4x1) at 0,0.
     * The halves of a double chest are 15 wide, with a lock of 1. */
    private static void draw(MaterialTextures.Block block, NativeImage chest, ChestType type) {
        int w = type == ChestType.SINGLE ? 14 : 15;
        box(block, chest, type, 0, 0, w, 5, 14, Face.INSIDE, Face.OUTSIDE);
        box(block, chest, type, 0, 19, w, 10, 14, Face.OUTSIDE, Face.INSIDE);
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
     * front is the fourth. The faces along the width have no edge where the other half continues them: the left half
     * is open towards -x, on the left of these faces except the front, seen from the other side.
     */
    private static void box(
            MaterialTextures.Block block,
            NativeImage chest,
            ChestType type,
            int u,
            int v,
            int w,
            int h,
            int d,
            Face bottom,
            Face top) {
        ChestType front = type.getOpposite();
        face(block, chest, type, u + d, v, w, d, bottom);
        face(block, chest, type, u + d + w, v, w, d, top);
        face(block, chest, ChestType.SINGLE, u, v + d, d, h, Face.OUTSIDE);
        face(block, chest, type, u + d, v + d, w, h, Face.OUTSIDE);
        face(block, chest, ChestType.SINGLE, u + d + w, v + d, d, h, Face.OUTSIDE);
        face(block, chest, front, u + 2 * d + w, v + d, w, h, Face.OUTSIDE);
    }

    /** @param open the side without edge: {@code LEFT}, {@code RIGHT}, or {@code SINGLE} for none */
    private static void face(
            MaterialTextures.Block block, NativeImage chest, ChestType open, int u, int v, int w, int h, Face face) {
        for (int x = 0; x < w; x++) {
            for (int y = 0; y < h; y++) {
                // Centered crop of the block: a 14-pixel face uses the 14 middle pixels of a 16-pixel block.
                int blockX = x + (open == ChestType.LEFT ? 0 : 1);
                // Many blocks have a darker border, which would draw a seam between the halves: mirror the pixels
                // inside.
                if (open == ChestType.LEFT && blockX < 2) {
                    blockX = 3 - blockX;
                } else if (open == ChestType.RIGHT && blockX > 13) {
                    blockX = 27 - blockX;
                }
                int blockY = y + (16 - h) / 2;
                // Distance to the closest edge.
                int left = open == ChestType.LEFT ? w : x;
                int right = open == ChestType.RIGHT ? w : w - 1 - x;
                int distance = Math.min(Math.min(left, right), Math.min(y, h - 1 - y));
                boolean edge = distance == 0;
                boolean wallTop = distance == 1;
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
