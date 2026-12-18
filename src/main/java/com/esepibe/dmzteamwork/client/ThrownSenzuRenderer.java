package com.esepibe.dmzteamwork.client;

import com.esepibe.dmzteamwork.entity.ThrownSenzuEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;

public class ThrownSenzuRenderer extends EntityRenderer<ThrownSenzuEntity> {

    private final ItemRenderer itemRenderer;

    public ThrownSenzuRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.itemRenderer = ctx.getItemRenderer();
    }

    @Override
    public void render(ThrownSenzuEntity entity, float entityYaw, float partialTick, PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        poseStack.pushPose();
        poseStack.translate(0.0, 0.16, 0.0);
        float spin = (entity.tickCount + partialTick) * 28.0f;
        poseStack.mulPose(Axis.YP.rotationDegrees(spin));
        poseStack.mulPose(Axis.XP.rotationDegrees(spin * 0.65f));
        poseStack.scale(0.85f, 0.85f, 0.85f);
        this.itemRenderer.renderStatic(
                entity.getBeanStack(),
                ItemDisplayContext.GROUND,
                15728880,
                OverlayTexture.NO_OVERLAY,
                poseStack,
                buffer,
                entity.level(),
                entity.getId()
        );
        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(ThrownSenzuEntity entity) {
        return InventoryMenu.BLOCK_ATLAS;
    }
}
