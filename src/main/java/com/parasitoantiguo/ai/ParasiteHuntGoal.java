package com.parasitoantiguo.ai;

import com.parasitoantiguo.entity.ParasiteEntity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;

import java.util.Comparator;
import java.util.EnumSet;

/** Selects all nearby mobs, including villagers, golems and modded living mobs. */
public final class ParasiteHuntGoal extends Goal {
    private final ParasiteEntity parasite;
    private LivingEntity target;

    public ParasiteHuntGoal(ParasiteEntity parasite) {
        this.parasite = parasite;
        setFlags(EnumSet.of(Flag.TARGET));
    }

    @Override
    public boolean canUse() {
        if (parasite.level().isClientSide) return false;

        LivingEntity current = parasite.getTarget();
        if (current != null && current.isAlive() && isValid(current)) return false;

        double range = parasite.getGrowthStage().detectionRange();
        double rangeSqr = range * range;
        target = parasite.level().getEntitiesOfClass(
                        LivingEntity.class,
                        parasite.getBoundingBox().inflate(range),
                        entity -> entity != parasite && entity.isAlive()
                                && parasite.distanceToSqr(entity) <= rangeSqr
                                && isValid(entity))
                .stream()
                .min(Comparator.comparingInt(this::priority)
                        .thenComparingDouble(parasite::distanceToSqr))
                .orElse(null);

        return target != null;
    }

    private boolean isValid(LivingEntity entity) {
        if (entity instanceof Player player) {
            return parasite.getAgeDays() >= 10 && !player.isCreative() && !player.isSpectator();
        }
        if (entity instanceof ParasiteEntity rival) {
            // The dominant specimen hunts the weaker one; the victim can retaliate when hit.
            return rival != parasite && ParasiteEntity.isDominantThan(parasite, rival);
        }
        // Mob covers vanilla animals, villagers, iron golems, monsters and modded mobs.
        return entity instanceof Mob;
    }

    private int priority(LivingEntity entity) {
        if (entity instanceof ParasiteEntity) return -1;
        if (entity instanceof Mob mob && mob.getTarget() instanceof Player player
                && !player.isCreative() && !player.isSpectator()) return 0;
        if (entity instanceof Monster || entity instanceof net.minecraft.world.entity.animal.IronGolem) return 1;
        return 2;
    }

    @Override
    public void start() {
        parasite.setTarget(target);
    }

    @Override
    public boolean canContinueToUse() {
        return target != null && target.isAlive() && isValid(target)
                && parasite.distanceToSqr(target) < 2304.0D;
    }

    @Override
    public void stop() {
        if (parasite.getTarget() == target) parasite.setTarget(null);
        target = null;
    }
}
