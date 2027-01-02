package com.parasitoantiguo.registry;

import com.parasitoantiguo.ParasitoAntiguo;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = ParasitoAntiguo.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class ModCreativeTabs {
    private ModCreativeTabs() {}

    @SubscribeEvent
    public static void addItems(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey().equals(CreativeModeTabs.SPAWN_EGGS)) {
            event.accept(ModItems.PARASITE_SPAWN_EGG.get());
        } else if (event.getTabKey().equals(CreativeModeTabs.INGREDIENTS)) {
            event.accept(ModItems.DARK_BULB.get());
            event.accept(ModItems.PARASITE_EGG.get());
            event.accept(ModItems.BLACK_COCOON.get());
        } else if (event.getTabKey().equals(CreativeModeTabs.FOOD_AND_DRINKS)) {
            event.accept(ModItems.COOKIE_OFFERING.get());
            event.accept(ModItems.SUGAR_OFFERING.get());
            event.accept(ModItems.CAKE_OFFERING.get());
        }
    }
}
