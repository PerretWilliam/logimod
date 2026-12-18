package fr.perret.logimod.material.client;

import com.mojang.blaze3d.platform.NativeImage;
import fr.perret.logimod.LogiMod;
import fr.perret.logimod.material.Material;
import java.io.FileNotFoundException;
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
 * Textures of the blocks drawn by a block entity renderer, one per material. Order of preference:
 *
 * <ol>
 *   <li>{@code <namespace>:textures/entity/<folder>/<material><suffix>.png} from a resource pack, drawn as is;
 *   <li>built at runtime by the {@link Painter} from the block texture named by the material ({@code "texture"}), read
 *       from the loaded resource packs;
 *   <li>none: the renderer tints its grayscale base with the material color.
 * </ol>
 *
 * Building from the player's own resources means no vanilla texture is copied into the mod.
 */
public final class MaterialTextures {
    private static final float EDGE = 0.55F;
    /** Darkening the edges of a dark block hides them: they are lightened instead, by this amount per channel. */
    private static final int DARK_BLOCK_EDGE = 70;

    private static final int DARK_BLOCK_BRIGHTNESS = 60;

    private final String folder;
    private final String suffix;
    private final int width;
    private final int height;
    private final Painter painter;
    private final Map<ResourceKey<Material>, Optional<ResourceLocation>> textures = new HashMap<>();

    public MaterialTextures(String folder, String suffix, int width, int height, Painter painter) {
        this.folder = folder;
        this.suffix = suffix;
        this.width = width;
        this.height = height;
        this.painter = painter;
    }

    /** Draws the whole target texture from the block of the material. */
    @FunctionalInterface
    public interface Painter {
        void paint(Block block, NativeImage target) throws IOException;
    }

    /** Block texture of a material, read as 16x16 whatever its resolution. */
    public record Block(NativeImage image, boolean dark) {
        public int pixel(int x, int y) {
            return sample(image, x, y);
        }

        /** The pixel, shaded so that it stands out as an edge. */
        public int edge(int x, int y) {
            return dark ? add(pixel(x, y), DARK_BLOCK_EDGE) : scale(pixel(x, y), EDGE);
        }
    }

    public Optional<ResourceLocation> get(ResourceKey<Material> key, Optional<Material> material) {
        return textures.computeIfAbsent(
                key, k -> custom(k).or(() -> material.flatMap(Material::texture).flatMap(block -> build(k, block))));
    }

    /** Frees the built textures; called when the resources reload. */
    public void clear() {
        var manager = Minecraft.getInstance().getTextureManager();
        textures.values()
                .forEach(texture -> texture.filter(id -> id.getPath().startsWith("dynamic/"))
                        .ifPresent(manager::release));
        textures.clear();
    }

    private Optional<ResourceLocation> custom(ResourceKey<Material> key) {
        ResourceLocation texture =
                key.location().withPath(path -> "textures/entity/" + folder + "/" + path + suffix + ".png");
        return Minecraft.getInstance().getResourceManager().getResource(texture).map(resource -> texture);
    }

    private Optional<ResourceLocation> build(ResourceKey<Material> key, ResourceLocation block) {
        ResourceLocation material = key.location();
        try (NativeImage source = read(block)) {
            NativeImage target = new NativeImage(width, height, true);
            painter.paint(new Block(source, brightness(source) < DARK_BLOCK_BRIGHTNESS), target);
            ResourceLocation id =
                    LogiMod.id("dynamic/" + folder + "/" + material.getNamespace() + "/" + material.getPath() + suffix);
            Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(target));
            return Optional.of(id);
        } catch (IOException e) {
            LogiMod.LOG.warn("Cannot build the {} texture of material {} from {}", folder, material, block, e);
            return Optional.empty();
        }
    }

    /** Reads a texture from the loaded resource packs, given its id without folder nor extension. */
    public static NativeImage read(ResourceLocation texture) throws IOException {
        ResourceLocation file = texture.withPath(path -> "textures/" + path + ".png");
        var resource = Minecraft.getInstance()
                .getResourceManager()
                .getResource(file)
                .orElseThrow(() -> new FileNotFoundException(file.toString()));
        try (InputStream stream = resource.open()) {
            return NativeImage.read(stream);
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

    /** Pixel of a 16x16 grid laid over a block texture, whatever its resolution; animations use their first frame. */
    public static int sample(NativeImage block, int x, int y) {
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
    public static int scale(int color, float factor) {
        int result = color & 0xFF000000;
        for (int shift = 0; shift < 24; shift += 8) {
            int channel = Math.min(255, Math.round(((color >> shift) & 0xFF) * factor));
            result |= channel << shift;
        }
        return result;
    }
}
