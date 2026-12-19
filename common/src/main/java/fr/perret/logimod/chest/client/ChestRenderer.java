package fr.perret.logimod.chest.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import fr.perret.logimod.LogiMod;
import fr.perret.logimod.chest.ChestBlock;
import fr.perret.logimod.chest.ChestBlockEntity;
import fr.perret.logimod.material.Material;
import fr.perret.logimod.registry.ModComponents;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.model.geom.ModelLayerLocation;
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
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Draws chests with the vanilla chest model and the texture chosen by {@link ChestTextures}, or the grayscale base
 * tinted with the material color. The custom name is written on the sides when the camera is closer than 8 blocks.
 */
public class ChestRenderer implements BlockEntityRenderer<ChestBlockEntity> {
    private static final double NAME_DISTANCE_SQR = 8 * 8;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int NAME_COLOR = 0xFFFFFFFF;
    private static final int NAME_OUTLINE = 0xFF000000;
    /** The lock of a linked chest shows that it is one. */
    private static final int LINKED_LOCK = 0xFF2BD9B4;

    // Shared with the item renderer, which has no context of its own. Renderers are recreated on every resource
    // reload, which also clears the texture cache when a resource pack adds or removes a texture.
    private static final Map<ChestType, Model> MODELS = new EnumMap<>(ChestType.class);

    private record Model(ModelPart bottom, ModelPart lid, ModelPart lock, ResourceLocation baseTexture) {
        static Model bake(BlockEntityRendererProvider.Context context, ModelLayerLocation layer, ChestType type) {
            ModelPart root = context.bakeLayer(layer);
            return new Model(
                    root.getChild("bottom"),
                    root.getChild("lid"),
                    root.getChild("lock"),
                    LogiMod.id("textures/entity/chest/base" + ChestTextures.suffix(type) + ".png"));
        }
    }

    private final BlockEntityRendererProvider.Context context;

    public ChestRenderer(BlockEntityRendererProvider.Context context) {
        this.context = context;
        MODELS.put(ChestType.SINGLE, Model.bake(context, ModelLayers.CHEST, ChestType.SINGLE));
        MODELS.put(ChestType.LEFT, Model.bake(context, ModelLayers.DOUBLE_CHEST_LEFT, ChestType.LEFT));
        MODELS.put(ChestType.RIGHT, Model.bake(context, ModelLayers.DOUBLE_CHEST_RIGHT, ChestType.RIGHT));
        ChestTextures.clear();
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
        ChestType type = chest.getBlockState().getValue(ChestBlock.TYPE);
        renderModel(
                type,
                pose,
                buffers,
                light,
                overlay,
                chest.materialKey(),
                chest.material(),
                chest.isLinked(),
                1.0F - openness * openness * openness);
        Component name = chest.sharedName();
        if (name != null && isCameraClose(chest)) {
            renderName(pose, buffers, light, name, type);
        }
        pose.popPose();
    }

    private boolean isCameraClose(ChestBlockEntity chest) {
        Vec3 camera = context.getBlockEntityRenderDispatcher().camera.getPosition();
        return camera.distanceToSqr(Vec3.atCenterOf(chest.getBlockPos())) < NAME_DISTANCE_SQR;
    }

    /**
     * On the four sides of the body, under the lock, so the name reads whichever side faces the player. Light text with
     * a dark outline stays readable on any material color. On a double chest, the right half writes it in the middle of
     * the front and back, and each half on its own end.
     */
    private void renderName(PoseStack pose, MultiBufferSource buffers, int light, Component name, ChestType type) {
        Font font = context.getFont();
        FormattedCharSequence text = name.getVisualOrderText();
        int width = font.width(text);
        boolean isDouble = type != ChestType.SINGLE;
        for (int side = 0; side < 4; side++) {
            boolean end = side % 2 == 1;
            // Side 1 is +x, where the right half meets the left one.
            if (type == ChestType.LEFT && side != 1 || type == ChestType.RIGHT && side == 1) {
                continue;
            }
            float shift = !isDouble || end ? 0.0F : side == 0 ? 0.5F : -0.5F;
            float scale = Math.min(1.0F / 96.0F, (isDouble && !end ? 1.7F : 0.8F) / width);
            pose.pushPose();
            pose.translate(0.5F, 0.0F, 0.5F);
            pose.mulPose(Axis.YP.rotationDegrees(side * 90.0F));
            pose.translate(shift, 0.3F, 7.0F / 16.0F + 0.005F);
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
        if (MODELS.isEmpty()) {
            return;
        }
        ResourceKey<Material> key = stack.get(ModComponents.MATERIAL);
        var level = Minecraft.getInstance().level;
        Optional<Material> material =
                key == null || level == null ? Optional.empty() : Material.resolve(level.registryAccess(), key);
        renderModel(ChestType.SINGLE, pose, buffers, light, overlay, key, material, false, 0.0F);
    }

    private static void renderModel(
            ChestType type,
            PoseStack pose,
            MultiBufferSource buffers,
            int light,
            int overlay,
            @Nullable ResourceKey<Material> key,
            Optional<Material> material,
            boolean linked,
            float openness) {
        Optional<ResourceLocation> texture =
                key == null ? Optional.empty() : ChestTextures.of(type).get(key, material);
        Model model = MODELS.get(type);
        VertexConsumer consumer = buffers.getBuffer(RenderType.entityCutout(texture.orElse(model.baseTexture())));
        int tint = texture.isPresent()
                ? WHITE
                : 0xFF000000 | material.map(Material::color).orElse(Material.DEFAULT_COLOR);
        model.lid().xRot = -(openness * ((float) Math.PI / 2.0F));
        model.lock().xRot = model.lid().xRot;
        model.lid().render(pose, consumer, light, overlay, tint);
        model.lock().render(pose, consumer, light, overlay, linked ? LINKED_LOCK : tint);
        model.bottom().render(pose, consumer, light, overlay, tint);
    }
}
