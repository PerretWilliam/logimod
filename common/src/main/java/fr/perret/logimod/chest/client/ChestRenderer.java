package fr.perret.logimod.chest.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import fr.perret.logimod.LogiMod;
import fr.perret.logimod.chest.ChestBlock;
import fr.perret.logimod.chest.ChestBlockEntity;
import fr.perret.logimod.material.Material;
import fr.perret.logimod.registry.ModComponents;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Draws chests with the vanilla chest model. Texture: {@code <namespace>/textures/entity/chest/<material>.png} when a
 * resource pack provides it, untinted; otherwise {@code logimod:textures/entity/chest/base.png} tinted with the
 * material color. The custom name is written on the front when the camera is closer than 8 blocks.
 */
public class ChestRenderer implements BlockEntityRenderer<ChestBlockEntity> {
    private static final ResourceLocation BASE_TEXTURE = LogiMod.id("textures/entity/chest/base.png");
    private static final double NAME_DISTANCE_SQR = 8 * 8;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int NAME_COLOR = 0xFFFFFFFF;
    private static final int NAME_OUTLINE = 0xFF000000;

    // Shared with the item renderer, which has no context of its own. Renderers are recreated on every resource
    // reload, which also clears the texture cache when a resource pack adds or removes a texture.
    private static ModelPart bottom;
    private static ModelPart lid;
    private static ModelPart lock;
    private static final Map<ResourceKey<Material>, Optional<ResourceLocation>> CUSTOM_TEXTURES = new HashMap<>();

    private final BlockEntityRendererProvider.Context context;

    public ChestRenderer(BlockEntityRendererProvider.Context context) {
        this.context = context;
        ModelPart root = context.bakeLayer(ModelLayers.CHEST);
        bottom = root.getChild("bottom");
        lid = root.getChild("lid");
        lock = root.getChild("lock");
        CUSTOM_TEXTURES.clear();
    }

    @Override
    public void render(
            ChestBlockEntity chest,
            float partialTick,
            PoseStack pose,
            MultiBufferSource buffers,
            int light,
            int overlay) {
        pose.pushPose();
        pose.translate(0.5F, 0.5F, 0.5F);
        pose.mulPose(Axis.YP.rotationDegrees(
                -chest.getBlockState().getValue(ChestBlock.FACING).toYRot()));
        pose.translate(-0.5F, -0.5F, -0.5F);
        float openness = 1.0F - chest.getOpenNess(partialTick);
        renderModel(
                pose,
                buffers,
                light,
                overlay,
                chest.materialKey(),
                chest.color(),
                1.0F - openness * openness * openness);
        Component name = chest.getCustomName();
        if (name != null && isCameraClose(chest)) {
            renderName(pose, buffers, light, name);
        }
        pose.popPose();
    }

    private boolean isCameraClose(ChestBlockEntity chest) {
        Vec3 camera = context.getBlockEntityRenderDispatcher().camera.getPosition();
        return camera.distanceToSqr(Vec3.atCenterOf(chest.getBlockPos())) < NAME_DISTANCE_SQR;
    }

    /**
     * On the four sides of the body, under the lock, so the name reads whichever side faces the player. Light text with
     * a dark outline stays readable on any material color.
     */
    private void renderName(PoseStack pose, MultiBufferSource buffers, int light, Component name) {
        Font font = context.getFont();
        FormattedCharSequence text = name.getVisualOrderText();
        int width = font.width(text);
        float scale = Math.min(1.0F / 96.0F, 0.8F / width);
        for (int side = 0; side < 4; side++) {
            pose.pushPose();
            pose.translate(0.5F, 0.0F, 0.5F);
            pose.mulPose(Axis.YP.rotationDegrees(side * 90.0F));
            pose.translate(0.0F, 0.3F, 7.0F / 16.0F + 0.005F);
            pose.scale(scale, -scale, scale);
            font.drawInBatch8xOutline(
                    text,
                    -width / 2.0F,
                    -font.lineHeight / 2.0F,
                    NAME_COLOR,
                    NAME_OUTLINE,
                    pose.last().pose(),
                    buffers,
                    light);
            pose.popPose();
        }
    }

    /** Item form: closed chest facing the viewer. */
    public static void renderItem(ItemStack stack, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (bottom == null) {
            return;
        }
        ResourceKey<Material> material = stack.get(ModComponents.MATERIAL);
        int color = Material.DEFAULT_COLOR;
        var level = Minecraft.getInstance().level;
        if (material != null && level != null) {
            color = Material.resolve(level.registryAccess(), material)
                    .map(Material::color)
                    .orElse(Material.DEFAULT_COLOR);
        }
        renderModel(pose, buffers, light, overlay, material, color, 0.0F);
    }

    private static void renderModel(
            PoseStack pose,
            MultiBufferSource buffers,
            int light,
            int overlay,
            @Nullable ResourceKey<Material> material,
            int color,
            float openness) {
        ResourceLocation custom =
                material == null ? null : customTexture(material).orElse(null);
        VertexConsumer consumer = buffers.getBuffer(RenderType.entityCutout(custom != null ? custom : BASE_TEXTURE));
        int tint = custom != null ? WHITE : 0xFF000000 | color;
        lid.xRot = -(openness * ((float) Math.PI / 2.0F));
        lock.xRot = lid.xRot;
        lid.render(pose, consumer, light, overlay, tint);
        lock.render(pose, consumer, light, overlay, tint);
        bottom.render(pose, consumer, light, overlay, tint);
    }

    private static Optional<ResourceLocation> customTexture(ResourceKey<Material> material) {
        return CUSTOM_TEXTURES.computeIfAbsent(material, key -> {
            ResourceLocation id = key.location();
            ResourceLocation texture = id.withPath("textures/entity/chest/" + id.getPath() + ".png");
            return Minecraft.getInstance()
                    .getResourceManager()
                    .getResource(texture)
                    .map(resource -> texture);
        });
    }
}
