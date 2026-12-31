package com.parasitoantiguo.client;

import com.parasitoantiguo.ParasitoAntiguo;
import com.parasitoantiguo.entity.ParasiteEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import com.mojang.blaze3d.vertex.PoseStack;

public class ParasiteRenderer extends MobRenderer<ParasiteEntity, ParasiteModel> {
    private static final ResourceLocation TEXTURE = new ResourceLocation(ParasitoAntiguo.MOD_ID, "textures/entity/parasite.png");
    public ParasiteRenderer(EntityRendererProvider.Context context) { super(context, new ParasiteModel(context.bakeLayer(ClientModEvents.PARASITE_LAYER)), 0.5F); }
    @Override public ResourceLocation getTextureLocation(ParasiteEntity entity) { return TEXTURE; }
    @Override protected void scale(ParasiteEntity entity, PoseStack poseStack, float partialTick) {
        float scale = entity.getGrowthStage().scale();
        poseStack.scale(scale, scale, scale);
    }
}
