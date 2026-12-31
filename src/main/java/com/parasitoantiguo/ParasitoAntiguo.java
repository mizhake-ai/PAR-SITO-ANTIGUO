package com.parasitoantiguo;

import com.mojang.logging.LogUtils;
import com.parasitoantiguo.registry.ModEntities;
import com.parasitoantiguo.registry.ModItems;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

@Mod(ParasitoAntiguo.MOD_ID)
public final class ParasitoAntiguo {
    public static final String MOD_ID = "parasitoantiguo";
    public static final Logger LOGGER = LogUtils.getLogger();

    public ParasitoAntiguo() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        ModEntities.register(bus);
        ModItems.register(bus);
        LOGGER.info("Parásito Antiguo inicializado");
    }
}
