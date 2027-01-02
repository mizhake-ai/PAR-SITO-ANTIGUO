package com.parasitoantiguo.ai;

import com.parasitoantiguo.entity.ParasiteEntity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;

import java.util.Comparator;
import java.util.EnumSet;

/**
 * Selects reachable prey. The parasite does not attack through walls and
 * periodically reconsiders targets instead of becoming locked onto stale prey.
 */
public final class ParasiteHuntGoal extends Goal {
    private final ParasiteEntity parasite;
    private LivingEntity target;
    private int nextRetargetTick;

    public ParasiteHuntGoal(ParasiteEntity parasite) {
        this.parasite = parasite;
        setFlags(EnumSet.of(Flag.TARGET));
    }

    @Override
    public boolean canUse() {
        if (parasite.level().isClientSide || parasite.getAgeDays() <= 5 && hasNearbyGolem()) {
            return false;
        }

        LivingEntity current = parasite.getTarget();
        if (current != null && current.isAlive() && isValid(current)
                && parasite.hasLineOfSight(current) && parasite.distanceToSqr(current) < 2304.0D
                && parasite.tickCount < nextRetargetTick) {
            return false;
        }

        double range = parasite.getGrowthStage().detectionRange();
        double rangeSqr = range * range;
        target = parasite.level().getEntitiesOfClass(
                        LivingEntity.class,
                        parasite.getBoundingBox().inflate(range),
                        entity -> entity != parasite && entity.isAlive()
                                && parasite.distanceToSqr(entity) <= rangeSqr
                                && parasite.hasLineOfSight(entity)
                                && isValid(entity))
                .stream()
                .min(Comparator.comparingInt(this::priority)
                        .thenComparingDouble(parasite::distanceToSqr))
                .orElse(null);

        if (target == current) {
            nextRetargetTick = parasite.tickCount + 20;
            return false;
        }
        return target != null;
    }

    private boolean hasNearbyGolem() {
        return !parasite.level().getEntitiesOfClass(IronGolem.class,
                parasite.getBoundingBox().inflate(12.0D),
                golem -> golem.isAlive() && parasite.hasLineOfSight(golem)).isEmpty();
    }

    private boolean isValid(LivingEntity entity) {
        if (entity instanceof Player player) {
            // The colossus follows remembered sound, not a permanently visible player.
            return parasite.getAgeDays() >= 10 && !player.isCreative() && !player.isSpectator()
                    && parasite.memory().hasRecentTrail(parasite.level().getGameTime(), 1200);
        }
        if (entity instanceof ParasiteEntity rival) return rival != parasite;
        if (entity instanceof IronGolem && parasite.getAgeDays() <= 5) return false;
        if (entity instanceof Monster || entity instanceof IronGolem) return true;
        // Passive prey are hunted only at close range, preventing the creature
        // from locking onto every distant chicken, sheep or villager.
        return entity instanceof Mob && parasite.distanceToSqr(entity) <= 64.0D;
    }

    private int priority(LivingEntity entity) {
        if (entity instanceof ParasiteEntity) return -2;
        if (entity instanceof Mob mob && mob.getTarget() == parasite) return -1;
        if (entity instanceof Mob mob && mob.getTarget() instanceof Player player
                && !player.isCreative() && !player.isSpectator()) return 0;
        if (entity instanceof Monster || entity instanceof IronGolem) return 1;
        return 2;
    }

    @Override
    public void start() {
        parasite.setTarget(target);
        nextRetargetTick = parasite.tickCount + 20;
    }

    @Override
    public boolean canContinueToUse() {
        LivingEntity current = parasite.getTarget();
        return target != null && target.isAlive() && isValid(target)
                && current == target && parasite.hasLineOfSight(target)
                && parasite.distanceToSqr(target) < 2304.0D;
    }

    @Override
    public void stop() {
        if (parasite.getTarget() == target) parasite.setTarget(null);
        target = null;
        nextRetargetTick = parasite.tickCount + 10;
    }
}
