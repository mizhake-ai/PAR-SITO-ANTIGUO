package com.parasitoantiguo.registry;

import com.parasitoantiguo.ParasitoAntiguo;
import com.parasitoantiguo.item.OfferingItem;
import net.minecraft.world.item.Item;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModItems {
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, ParasitoAntiguo.MOD_ID);
    public static final RegistryObject<Item> PARASITE_SPAWN_EGG = ITEMS.register("parasite_spawn_egg", () -> new ForgeSpawnEggItem(ModEntities.PARASITE, 0xD8D2C5, 0x5A342B, new Item.Properties()));
    public static final RegistryObject<Item> DARK_BULB = ITEMS.register("dark_bulb", () -> new Item(new Item.Properties().stacksTo(16)));
    public static final RegistryObject<Item> COOKIE_OFFERING = ITEMS.register("cookie_offering", () -> new OfferingItem(new Item.Properties(), OfferingItem.Kind.COOKIE));
    public static final RegistryObject<Item> SUGAR_OFFERING = ITEMS.register("sugar_offering", () -> new OfferingItem(new Item.Properties(), OfferingItem.Kind.SUGAR));
    public static final RegistryObject<Item> CAKE_OFFERING = ITEMS.register("cake_offering", () -> new OfferingItem(new Item.Properties(), OfferingItem.Kind.CAKE));
    public static final RegistryObject<Item> PARASITE_EGG = ITEMS.register("parasite_egg", () -> new Item(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> BLACK_COCOON = ITEMS.register("black_cocoon", () -> new Item(new Item.Properties().stacksTo(16)));
    private ModItems() {}
    public static void register(IEventBus bus) { ITEMS.register(bus); }
}
