package fr.perret.logimod.pipe.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.perret.logimod.pipe.FluidPipeBlock;
import fr.perret.logimod.pipe.FluidPipeBlockEntity;
import fr.perret.logimod.pipe.PipeConnection;
import fr.perret.logimod.platform.client.FluidLook;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.material.Fluids;

/** Draws the fluid inside the glass; the pipe itself is a static model. Empty pipes cost nothing. */
public class FluidPipeRenderer implements BlockEntityRenderer<FluidPipeBlockEntity> {
    // In pixels, slightly smaller than the glass of the core and of the arms.
    private static final float CORE = 4.5F;
    private static final float ARM = 5.5F;

    public FluidPipeRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(
            FluidPipeBlockEntity pipe,
            float partialTick,
            PoseStack pose,
            MultiBufferSource buffers,
            int light,
            int overlay) {
        var fluid = pipe.shown();
        var state = pipe.getBlockState();
        if (fluid == Fluids.EMPTY || pipe.getLevel() == null || state.getValue(FluidPipeBlock.CLOGGED)) {
            return;
        }
        var look = FluidLook.INSTANCE;
        var box = new Box(
                buffers.getBuffer(RenderType.entityTranslucentCull(InventoryMenu.BLOCK_ATLAS)),
                pose.last(),
                look.sprite(pipe.getLevel(), pipe.getBlockPos(), fluid),
                0xFF000000 | look.color(pipe.getLevel(), pipe.getBlockPos(), fluid),
                fluid.defaultFluidState().is(FluidTags.LAVA) ? LightTexture.FULL_BRIGHT : light);
        box.draw(CORE, CORE, CORE, 16 - CORE, 16 - CORE, 16 - CORE, null);
        var block = (FluidPipeBlock) state.getBlock();
        for (Direction face : Direction.values()) {
            if (state.getValue(block.connection(face)) != PipeConnection.NONE) {
                box.drawArm(face);
            }
        }
    }

    private record Box(VertexConsumer buffer, PoseStack.Pose pose, TextureAtlasSprite sprite, int color, int light) {
        void drawArm(Direction face) {
            float[] min = {ARM, ARM, ARM};
            float[] max = {16 - ARM, 16 - ARM, 16 - ARM};
            int axis = face.getAxis().ordinal();
            boolean positive = face.getAxisDirection() == Direction.AxisDirection.POSITIVE;
            min[axis] = positive ? 16 - CORE : 0;
            max[axis] = positive ? 16 : CORE;
            draw(min[0], min[1], min[2], max[0], max[1], max[2], face.getAxis());
        }

        /** Skips the two ends of an arm: they touch the core and the next pipe. */
        void draw(float x1, float y1, float z1, float x2, float y2, float z2, Direction.Axis open) {
            if (open != Direction.Axis.Y) {
                quad(Direction.DOWN, x1, z1, x2, z2, x1, y1, z1, x2, y1, z1, x2, y1, z2, x1, y1, z2);
                quad(Direction.UP, x1, z1, x2, z2, x1, y2, z2, x2, y2, z2, x2, y2, z1, x1, y2, z1);
            }
            if (open != Direction.Axis.Z) {
                quad(Direction.NORTH, x1, y1, x2, y2, x2, y1, z1, x1, y1, z1, x1, y2, z1, x2, y2, z1);
                quad(Direction.SOUTH, x1, y1, x2, y2, x1, y1, z2, x2, y1, z2, x2, y2, z2, x1, y2, z2);
            }
            if (open != Direction.Axis.X) {
                quad(Direction.WEST, z1, y1, z2, y2, x1, y1, z1, x1, y1, z2, x1, y2, z2, x1, y2, z1);
                quad(Direction.EAST, z1, y1, z2, y2, x2, y1, z2, x2, y1, z1, x2, y2, z1, x2, y2, z2);
            }
        }

        /** Four corners, counterclockwise seen from outside, with the matching part of the texture. */
        private void quad(Direction face, float u1, float v1, float u2, float v2, float... corners) {
            float[] u = {u1, u2, u2, u1};
            float[] v = {v1, v1, v2, v2};
            for (int i = 0; i < 4; i++) {
                buffer.addVertex(pose, corners[i * 3] / 16, corners[i * 3 + 1] / 16, corners[i * 3 + 2] / 16)
                        .setColor(color)
                        .setUv(sprite.getU(u[i] / 16), sprite.getV(v[i] / 16))
                        .setOverlay(OverlayTexture.NO_OVERLAY)
                        .setLight(light)
                        .setNormal(pose, face.getStepX(), face.getStepY(), face.getStepZ());
            }
        }
    }
}
