package com.parasitoantiguo.item;

import com.parasitoantiguo.entity.ParasiteEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public class OfferingItem extends Item {
    public enum Kind { COOKIE, SUGAR, CAKE }
    private final Kind kind;
    public OfferingItem(Properties properties, Kind kind){super(properties);this.kind=kind;}
    public Kind kind(){return kind;}
    public static void consumeOffer(ParasiteEntity parasite, ItemEntity itemEntity, Kind kind){
        if(parasite.getAgeDays()>=10){itemEntity.discard();return;}
        switch(kind){
            case COOKIE -> {
                parasite.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.WEAKNESS, 20 * 90, 1));
                parasite.hurt(parasite.damageSources().magic(), 4.0F);
            }
            case SUGAR -> parasite.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.POISON, 20 * 30, 1));
            case CAKE -> parasite.hurt(parasite.damageSources().magic(), parasite.getHealth() + 1.0F);
        }
        itemEntity.discard();
    }
}
