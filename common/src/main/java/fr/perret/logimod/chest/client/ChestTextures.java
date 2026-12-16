package fr.perret.logimod.chest.client;

import com.mojang.blaze3d.platform.NativeImage;
import fr.perret.logimod.LogiMod;
import fr.perret.logimod.material.Material;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;

/**
 * Chest textures, in the vanilla chest layout (64x64). Order of preference:
 *
 * <ol>
 *   <li>{@code <namespace>:textures/entity/chest/<material>.png} from a resource pack, drawn as is;
 *   <li>built at runtime from the block texture named by the material ({@code "texture"}), read from the loaded
 *       resource packs: each face is cut from the block, its edges darkened, the inside drawn dark;
 *   <li>none: the renderer tints the grayscale base with the material color.
 * </ol>
 *
 * Building from the player's own resources means no vanilla texture is copied into the mod.
 */
final class ChestTextures {
    private static final int SIZE = 64;
    private static final float EDGE = 0.55F;
    /** Darkening the edges of a dark block hides them: they are lightened instead, by this amount per channel. */
    private static final int DARK_BLOCK_EDGE = 70;

    private static final int DARK_BLOCK_BRIGHTNESS = 60;
    private static final float INSIDE = 0.3F;

    private final Map<ResourceKey<Material>, Optional<ResourceLocation>> textures = new HashMap<>();

    Optional<ResourceLocation> get(ResourceKey<Material> key, Optional<Material> material) {
        return textures.computeIfAbsent(
                key, k -> custom(k).or(() -> material.flatMap(m -> m.texture()).flatMap(block -> build(k, block))));
    }

    /** Frees the built textures; called when the resources reload. */
    void clear() {
        var manager = Minecraft.getInstance().getTextureManager();
        textures.values()
                .forEach(texture -> texture.filter(id -> id.getPath().startsWith("dynamic/"))
                        .ifPresent(manager::release));
        textures.clear();
    }

    private static Optional<ResourceLocation> custom(ResourceKey<Material> key) {
        ResourceLocation id = key.location();
        ResourceLocation texture = id.withPath("textures/entity/chest/" + id.getPath() + ".png");
        return Minecraft.getInstance().getResourceManager().getResource(texture).map(resource -> texture);
    }

    private static Optional<ResourceLocation> build(ResourceKey<Material> key, ResourceLocation block) {
        ResourceLocation file = block.withPath("textures/" + block.getPath() + ".png");
        var resource = Minecraft.getInstance().getResourceManager().getResource(file);
        if (resource.isEmpty()) {
            LogiMod.LOG.warn("Texture {} of material {} not found", file, key.location());
            return Optional.empty();
        }
        try (InputStream stream = resource.get().open();
                NativeImage source = NativeImage.read(stream)) {
            NativeImage chest = new NativeImage(SIZE, SIZE, true);
            draw(source, chest);
            ResourceLocation id = LogiMod.id("dynamic/chest/" + key.location().getNamespace() + "/"
                    + key.location().getPath());
            Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(chest));
            return Optional.of(id);
        } catch (IOException e) {
            LogiMod.LOG.warn("Cannot read texture {} of material {}", file, key.location(), e);
            return Optional.empty();
        }
    }

    /** Same layout as the vanilla chest: lid (14x5x14) at 0,0, body (14x10x14) at 0,19, lock (2x4x1) at 0,0. */
    private static void draw(NativeImage block, NativeImage chest) {
        boolean dark = brightness(block) < DARK_BLOCK_BRIGHTNESS;
        box(block, chest, 0, 0, 14, 5, 14, Face.INSIDE, Face.OUTSIDE, dark);
        box(block, chest, 0, 19, 14, 10, 14, Face.OUTSIDE, Face.INSIDE, dark);
        // Lock: the block, brighter, without frame.
        for (int x = 0; x < 6; x++) {
            for (int y = 0; y < 5; y++) {
                boolean used = (y == 0 && x >= 1 && x < 5) || y >= 1;
                if (used) {
                    chest.setPixelRGBA(x, y, scale(sample(block, x, y), 1.3F));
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
            NativeImage block,
            NativeImage chest,
            int u,
            int v,
            int w,
            int h,
            int d,
            Face bottom,
            Face top,
            boolean dark) {
        face(block, chest, u + d, v, w, d, bottom, dark);
        face(block, chest, u + d + w, v, w, d, top, dark);
        face(block, chest, u, v + d, d, h, Face.OUTSIDE, dark);
        face(block, chest, u + d, v + d, w, h, Face.OUTSIDE, dark);
        face(block, chest, u + d + w, v + d, d, h, Face.OUTSIDE, dark);
        face(block, chest, u + 2 * d + w, v + d, w, h, Face.OUTSIDE, dark);
    }

    private static void face(
            NativeImage block, NativeImage chest, int u, int v, int w, int h, Face face, boolean dark) {
        for (int x = 0; x < w; x++) {
            for (int y = 0; y < h; y++) {
                // Centered crop of the block: a 14-pixel face uses the 14 middle pixels of a 16-pixel block.
                int pixel = sample(block, x + (16 - w) / 2, y + (16 - h) / 2);
                boolean edge = x == 0 || y == 0 || x == w - 1 || y == h - 1;
                boolean wallTop = x == 1 || y == 1 || x == w - 2 || y == h - 2;
                int color;
                if (edge) {
                    color = dark ? add(pixel, DARK_BLOCK_EDGE) : scale(pixel, EDGE);
                } else {
                    color = scale(pixel, face == Face.INSIDE && !wallTop ? INSIDE : 1.0F);
                }
                chest.setPixelRGBA(u + x, v + y, color);
            }
        }
    }

    /** Average of the three channels over the block, 0 to 255. */
    private static int brightness(NativeImage block) {
        long sum = 0;
        for (int x = 0; x < 16; x++) {
            for (int y = 0; y < 16; y++) {
                int pixel = sample(block, x, y);
                sum += (pixel & 0xFF) + (pixel >> 8 & 0xFF) + (pixel >> 16 & 0xFF);
            }
        }
        return (int) (sum / (16 * 16 * 3));
    }

    /** Pixel of a 16x16 grid laid over the block texture, whatever its resolution; animations use their first frame. */
    private static int sample(NativeImage block, int x, int y) {
        int size = block.getWidth();
        int pixel = block.getPixelRGBA(Math.floorMod(x, 16) * size / 16, Math.floorMod(y, 16) * size / 16);
        return pixel | 0xFF000000;
    }

    /** Adds to the three color channels and keeps the alpha. */
    private static int add(int color, int amount) {
        int result = color & 0xFF000000;
        for (int shift = 0; shift < 24; shift += 8) {
            result |= Math.min(255, ((color >> shift) & 0xFF) + amount) << shift;
        }
        return result;
    }

    /** Scales the three color channels, whichever their order, and keeps the alpha. */
    private static int scale(int color, float factor) {
        int result = color & 0xFF000000;
        for (int shift = 0; shift < 24; shift += 8) {
            int channel = Math.min(255, Math.round(((color >> shift) & 0xFF) * factor));
            result |= channel << shift;
        }
        return result;
    }
}
