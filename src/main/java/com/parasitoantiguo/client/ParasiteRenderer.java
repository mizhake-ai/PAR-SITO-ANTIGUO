package com.parasitoantiguo.client;

import com.parasitoantiguo.ParasitoAntiguo;
import com.parasitoantiguo.entity.ParasiteEntity;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;

/** Renders the imported, animated GLB mesh instead of Minecraft's temporary cube model. */
public final class ParasiteRenderer extends EntityRenderer<ParasiteEntity> {
    private static final ResourceLocation TEXTURE =
            new ResourceLocation(ParasitoAntiguo.MOD_ID, "dynamic/deep_monstrosity_diffuse");

    public ParasiteRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.8F;
    }

    @Override
    public void render(ParasiteEntity entity, float entityYaw, float partialTick,
                       com.mojang.blaze3d.vertex.PoseStack poseStack,
                       net.minecraft.client.renderer.MultiBufferSource buffers, int packedLight) {
        GltfParasiteModel.get().render(entity, entityYaw, partialTick, poseStack, buffers, packedLight);
        super.render(entity, entityYaw, partialTick, poseStack, buffers, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(ParasiteEntity entity) {
        return TEXTURE;
    }
}