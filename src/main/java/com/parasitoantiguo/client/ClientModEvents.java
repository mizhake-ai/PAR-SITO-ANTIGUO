package com.parasitoantiguo.client;

import com.parasitoantiguo.ParasitoAntiguo;
import com.parasitoantiguo.registry.ModEntities;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = ParasitoAntiguo.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientModEvents {
    public static final ModelLayerLocation PARASITE_LAYER = new ModelLayerLocation(new ResourceLocation(ParasitoAntiguo.MOD_ID, "parasite"), "main");
    private ClientModEvents() {}
    @SubscribeEvent public static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) { event.registerLayerDefinition(PARASITE_LAYER, ParasiteModel::createBodyLayer); }
    @SubscribeEvent public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) { event.registerEntityRenderer(ModEntities.PARASITE.get(), ParasiteRenderer::new); }
}
