package com.parasitoantiguo.registry;

import com.parasitoantiguo.ParasitoAntiguo;
import com.parasitoantiguo.entity.ParasiteEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

@Mod.EventBusSubscriber(modid = ParasitoAntiguo.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, ParasitoAntiguo.MOD_ID);

    public static final RegistryObject<EntityType<ParasiteEntity>> PARASITE = ENTITY_TYPES.register("parasite",
            () -> EntityType.Builder.of(ParasiteEntity::new, MobCategory.MONSTER)
                    .sized(0.75F, 0.9F).clientTrackingRange(12).updateInterval(2).build("parasitoantiguo:parasite"));

    private ModEntities() {}
    public static void register(IEventBus bus) { ENTITY_TYPES.register(bus); }

    @SubscribeEvent
    public static void registerAttributes(EntityAttributeCreationEvent event) {
        event.put(PARASITE.get(), ParasiteEntity.createAttributes().build());
    }
}
