package fr.perret.logimod.furnace.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.perret.logimod.LogiMod;
import fr.perret.logimod.furnace.FurnaceBlock;
import fr.perret.logimod.furnace.FurnaceBlockEntity;
import fr.perret.logimod.material.Material;
import fr.perret.logimod.registry.ModComponents;
import java.util.Optional;
import java.util.function.ToIntFunction;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** Draws furnaces as a cube with the texture chosen by {@link FurnaceTextures}, or the tinted grayscale base. */
public class FurnaceRenderer implements BlockEntityRenderer<FurnaceBlockEntity> {
    private static final ResourceLocation BASE = LogiMod.id("textures/entity/furnace/base.png");
    private static final ResourceLocation BASE_LIT = LogiMod.id("textures/entity/furnace/base_lit.png");
    private static final int WHITE = 0xFFFFFFFF;

    /** Renderers are recreated on every resource reload: the textures are rebuilt from the new resources. */
    public FurnaceRenderer(BlockEntityRendererProvider.Context context) {
        FurnaceTextures.UNLIT.clear();
        FurnaceTextures.LIT.clear();
    }

    @Override
    public void render(
            FurnaceBlockEntity furnace,
            float partialTick,
            PoseStack pose,
            MultiBufferSource buffers,
            int light,
            int overlay) {
        var level = furnace.getLevel();
        if (level == null) {
            return;
        }
        // The block is opaque, so there is no light at its own position: each face uses the light in front of it.
        renderCube(
                pose,
                buffers,
                face -> LevelRenderer.getLightColor(level, furnace.getBlockPos().relative(face)),
                overlay,
                furnace.getBlockState().getValue(FurnaceBlock.FACING),
                furnace.getBlockState().getValue(FurnaceBlock.LIT),
                furnace.materialKey(),
                furnace.material());
    }

    /** A wall of furnaces must not open up beyond the 64 blocks of other block entities. */
    @Override
    public int getViewDistance() {
        return 256;
    }

    /** Item form: unlit, facing the viewer. */
    public static void renderItem(ItemStack stack, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        ResourceKey<Material> key = stack.get(ModComponents.MATERIAL);
        var level = Minecraft.getInstance().level;
        Optional<Material> material =
                key == null || level == null ? Optional.empty() : Material.resolve(level.registryAccess(), key);
        renderCube(pose, buffers, face -> light, overlay, Direction.SOUTH, false, key, material);
    }

    private static void renderCube(
            PoseStack pose,
            MultiBufferSource buffers,
            ToIntFunction<Direction> light,
            int overlay,
            Direction facing,
            boolean lit,
            @Nullable ResourceKey<Material> key,
            Optional<Material> material) {
        var textures = lit ? FurnaceTextures.LIT : FurnaceTextures.UNLIT;
        Optional<ResourceLocation> texture = key == null ? Optional.empty() : textures.get(key, material);
        VertexConsumer consumer = buffers.getBuffer(RenderType.entityCutout(texture.orElse(lit ? BASE_LIT : BASE)));
        int tint = texture.isPresent()
                ? WHITE
                : 0xFF000000 | material.map(Material::color).orElse(Material.DEFAULT_COLOR);
        for (Direction face : Direction.values()) {
            int tile = face == facing ? 0 : face.getAxis().isVertical() ? 2 : 1;
            renderFace(pose, consumer, face, tile, tint, light.applyAsInt(face), overlay);
        }
    }

    private static void renderFace(
            PoseStack pose, VertexConsumer consumer, Direction face, int tile, int tint, int light, int overlay) {
        pose.pushPose();
        pose.translate(0.5F, 0.5F, 0.5F);
        // Turns the upper face towards this direction; its north edge becomes the top of the side faces.
        pose.mulPose(face.getRotation());
        for (int corner = 0; corner < 4; corner++) {
            int u = corner / 2;
            int v = corner == 1 || corner == 2 ? 1 : 0;
            consumer.addVertex(pose.last(), u - 0.5F, 0.5F, v - 0.5F)
                    .setColor(tint)
                    .setUv((tile + u) / 3.0F, v)
                    .setOverlay(overlay)
                    .setLight(light)
                    .setNormal(pose.last(), 0.0F, 1.0F, 0.0F);
        }
        pose.popPose();
    }
}
