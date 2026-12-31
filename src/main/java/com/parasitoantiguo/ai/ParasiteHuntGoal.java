package com.parasitoantiguo.ai;

import com.parasitoantiguo.entity.ParasiteEntity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import java.util.EnumSet;
import java.util.Comparator;

/** Stage-aware sensory target selection. */
public final class ParasiteHuntGoal extends Goal {
    private final ParasiteEntity parasite;
    private LivingEntity target;
    public ParasiteHuntGoal(ParasiteEntity parasite) { this.parasite = parasite; setFlags(EnumSet.of(Flag.TARGET)); }
    @Override public boolean canUse() {
        if (parasite.level().isClientSide) return false;
        LivingEntity current = parasite.getTarget();
        if (current != null && current.isAlive() && !(current instanceof Player && parasite.getAgeDays() < 10)) return false;
        double range = parasite.getGrowthStage().detectionRange();
        target = parasite.level().getEntitiesOfClass(LivingEntity.class, parasite.getBoundingBox().inflate(range), e -> e.isAlive() && e != parasite && isValid(e))
                .stream().min(Comparator.comparingDouble(parasite::distanceToSqr)).orElse(null);
        if (target instanceof Player p) {
            double d = parasite.distanceToSqr(p);
            if (p.isCrouching() && d > 36.0D) return false;
            if (d > 1089.0D) return false;
        }
        return target != null;
    }
    private boolean isValid(LivingEntity e) {
        if (e instanceof Player) return parasite.getAgeDays() >= 10;
        if (e instanceof Animal || e instanceof Monster) return true;
        return false;
    }
    @Override public void start() { parasite.setTarget(target); }
    @Override public boolean canContinueToUse() { return target != null && target.isAlive() && parasite.distanceToSqr(target) < 2304.0D; }
    @Override public void stop() { if (parasite.getTarget() == target) parasite.setTarget(null); target = null; }
}
