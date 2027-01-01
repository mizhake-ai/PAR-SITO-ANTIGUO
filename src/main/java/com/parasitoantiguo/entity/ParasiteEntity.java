package com.parasitoantiguo.entity;

import com.parasitoantiguo.ai.ParasiteHuntGoal;
import com.parasitoantiguo.ai.ParasiteMemory;
import com.parasitoantiguo.growth.GrowthStage;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public class ParasiteEntity extends net.minecraft.world.entity.monster.Monster {
    private static final EntityDataAccessor<Integer> AGE_DAYS = SynchedEntityData.defineId(ParasiteEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> BEHAVIOR_STATE = SynchedEntityData.defineId(ParasiteEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> GRABBING = SynchedEntityData.defineId(ParasiteEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> COLOR_TICKS = SynchedEntityData.defineId(ParasiteEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<String> MODEL_ANIMATION = SynchedEntityData.defineId(ParasiteEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> ANIMATION_START_TICK = SynchedEntityData.defineId(ParasiteEntity.class, EntityDataSerializers.INT);
    private static final int COLOR_RECOVERY_TICKS = 1200;
    private int animationHoldUntil;
    private static final String[] ATTACK_ANIMATIONS = {
            "att_battle_1_01", "att_battle_3_01", "att_battle_3_02", "att_battle_4_start",
            "att_battle_5_01", "att_battle_6_01", "att_battle_7_01", "att_battle_8_01",
            "att_battle_9_01", "att_battle_10_01", "att_battle_11_01", "att_battle_12_01"
    };
    // Full clip durations (seconds converted to ticks), measured from the supplied GLB.
    private static final int[] ATTACK_DURATION_TICKS = {61, 30, 27, 40, 30, 30, 40, 30, 40, 95, 24, 24};
    private final ParasiteMemory memory = new ParasiteMemory();
    private long lastGrowthDay = Long.MIN_VALUE;
    private int tentacleCooldown;
    private int frenzyTicks;
    private int grabTicks;
    private int grabbedEntityId = -1;

    public ParasiteEntity(EntityType<? extends net.minecraft.world.entity.monster.Monster> type, Level level) { super(type, level); }
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 1024.0D).add(Attributes.MOVEMENT_SPEED, 0.30D)
                .add(Attributes.ATTACK_DAMAGE, 12.0D).add(Attributes.FOLLOW_RANGE, 64.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.85D).add(Attributes.ARMOR, 12.0D);
    }
    @Override protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(AGE_DAYS, 1);
        entityData.define(BEHAVIOR_STATE, 0);
        entityData.define(GRABBING, false);
        entityData.define(COLOR_TICKS, 0);
        entityData.define(MODEL_ANIMATION, "idle_normal_1");
        entityData.define(ANIMATION_START_TICK, 0);
    }
    @Override protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.15D, true));
        goalSelector.addGoal(7, new WaterAvoidingRandomStrollGoal(this, 0.75D));
        goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new ParasiteHuntGoal(this));
    }
    @Override public EntityDimensions getDimensions(Pose pose) {
        float scale = 0.01F * getGrowthScale();
        // Bounds match the source GLB accessor: ~624 x 306 x 430 model units.
        return EntityDimensions.scalable(624.0F * scale, 306.0F * scale);
    }
    @Override public void tick() {
        super.tick();
        if (level().isClientSide) return;
        if (tickCount % 10 == 0 && entityData.get(COLOR_TICKS) < COLOR_RECOVERY_TICKS) {
            entityData.set(COLOR_TICKS, Math.min(COLOR_RECOVERY_TICKS, entityData.get(COLOR_TICKS) + 10));
        }
        if (level() instanceof ServerLevel server) {
            long day = server.getDayTime() / 24000L;
            if (lastGrowthDay == Long.MIN_VALUE) lastGrowthDay = day;
            if (day > lastGrowthDay) { setAgeDays(getAgeDays() + (int)Math.min(day-lastGrowthDay, 365)); lastGrowthDay = day; refreshDimensions(); }
        }
        if (tentacleCooldown > 0) tentacleCooldown--;
        if (getAgeDays() >= 10) {
            if (getHealth() < getMaxHealth() && !getPersistentData().getBoolean("SwordAwakened")) heal(Math.min(8.0F, getMaxHealth()-getHealth()));
            if (tickCount % 30 == 0) frenzyPulse();
        }
        sensoryScan();
        redirectHostileAggro();
        if (grabTicks > 0) updateGrab();
        if (getTarget() != null && getTarget().isAlive()) {
            double d = distanceToSqr(getTarget());
            setBehaviorState(d > 25.0D ? 1 : 2);
            if (d < 196.0D && tentacleCooldown == 0 && grabTicks == 0) beginGrab(getTarget());
        } else {
            setBehaviorState(memory.hasRecentTrail(level().getGameTime(), 2400) ? 3 : 0);
            if (memory.hasRecentTrail(level().getGameTime(), 660)) getNavigation().moveTo(memory.lastKnown().getX()+0.5, memory.lastKnown().getY(), memory.lastKnown().getZ()+0.5, 0.85D);
        }
        if (horizontalCollision && getAgeDays() <= 9) setDeltaMovement(getDeltaMovement().x, 0.22D, getDeltaMovement().z);
        updateModelAnimation();
    }
    private void redirectHostileAggro() {
        if (getAgeDays() >= 10 || tickCount % 20 != 0) return;
        double range = Math.max(32.0D, getGrowthStage().detectionRange());
        for (Mob hostile : level().getEntitiesOfClass(Mob.class, getBoundingBox().inflate(range),
                mob -> mob != this && mob.isAlive() && mob.getTarget() instanceof Player)) {
            Player threatened = (Player) hostile.getTarget();
            if (threatened.isAlive() && threatened.distanceToSqr(this) <= range * range) {
                hostile.setTarget(this);
                if (getTarget() == null || !getTarget().isAlive()) setTarget(hostile);
            }
        }
    }

    private void updateModelAnimation() {
        if (isDeadOrDying()) {
            if (!"dead_1".equals(getModelAnimation())) setModelAnimation("dead_1", 100);
            return;
        }
        if (getModelAnimation().startsWith("att_") && tickCount < animationHoldUntil) return;
        boolean moving = getDeltaMovement().horizontalDistanceSqr() > 0.0015D;
        String wanted;
        if (getTarget() != null && getTarget().isAlive()) {
            wanted = moving ? "run_battle_1" : "idle_battle_1";
        } else {
            wanted = moving ? "walk_normal_1" : "idle_normal_1";
        }
        if (!wanted.equals(getModelAnimation())) setModelAnimation(wanted, 0);
    }

    @Override
    public boolean doHurtTarget(net.minecraft.world.entity.Entity target) {
        boolean hit = super.doHurtTarget(target);
        if (hit && !level().isClientSide) {
            int attackIndex = random.nextInt(ATTACK_ANIMATIONS.length);
            setModelAnimation(ATTACK_ANIMATIONS[attackIndex], ATTACK_DURATION_TICKS[attackIndex]);
        }
        return hit;
    }

    private void sensoryScan() {
        if (tickCount % 10 != 0) return;
        double range = getGrowthStage().detectionRange();
        Player p = level().getNearestPlayer(this, range);
        if (p != null) {
            double d = distanceToSqr(p);
            boolean quietSneaking = p.isCrouching() && d > 36.0D;
            boolean noisy = p.isSprinting() || p.isFallFlying()
                    || p.getDeltaMovement().horizontalDistanceSqr() > 0.025D;
            // The creature is blind: it updates its trail from sound/proximity only.
            if (!quietSneaking && (d <= 1.0D || d < 36.0D || noisy && d < range * range)) {
                memory.hear(p, level().getGameTime());
            }
        }
    }
    private void beginGrab(LivingEntity target) {
        if (target instanceof Player && getAgeDays() < 10) return;
        grabbedEntityId = target.getId();
        grabTicks = 34;
        tentacleCooldown = 100;
        setGrabbing(true);
        level().broadcastEntityEvent(this, (byte) 4);
    }
    private void updateGrab() {
        net.minecraft.world.entity.Entity entity = level().getEntity(grabbedEntityId);
        if (!(entity instanceof LivingEntity prey) || !prey.isAlive()) { grabTicks = 0; setGrabbing(false); grabbedEntityId = -1; return; }
        Vec3 towardMouth = position().add(0.0D, getBbHeight()*0.35D, 0.0D).subtract(prey.position());
        Vec3 pull = towardMouth.normalize().scale(0.26D);
        prey.setDeltaMovement(prey.getDeltaMovement().scale(0.35D).add(pull).add(0.0D, 0.36D, 0.0D));
        prey.hurtMarked = true;
        if (grabTicks == 12) prey.hurt(damageSources().mobAttack(this), getAgeDays() >= 10 ? 18.0F : 6.0F);
        if (grabTicks == 1) prey.setDeltaMovement(prey.getDeltaMovement().add(0.0D, 0.72D, 0.0D));
        grabTicks--;
        if (grabTicks <= 0) { setGrabbing(false); grabbedEntityId = -1; }
    }
    private void frenzyPulse() {
        if (!(level() instanceof ServerLevel server)) return;
        server.sendParticles(net.minecraft.core.particles.ParticleTypes.CLOUD, getX(), getY()+0.4, getZ(), 18, 1.4, 0.4, 1.4, 0.04);
        if (tickCount % 100 == 0 && level().getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING)) {
            BlockPos center = blockPosition();
            for (BlockPos pos : BlockPos.betweenClosed(center.offset(-1,0,-1), center.offset(1,2,1))) {
                net.minecraft.world.level.block.state.BlockState state = level().getBlockState(pos);
                if (state.isAir() || state.getDestroySpeed(level(), pos) < 0 || isProtectedBlock(pos, state)) continue;
                level().destroyBlock(pos, true, this);
            }
        }
    }
    private boolean isProtectedBlock(BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
        if (state.getBlock() instanceof BedBlock) return true;
        if (!(state.getBlock() instanceof ChestBlock)) return false;
        for (Player player : level().players()) {
            if (player instanceof ServerPlayer serverPlayer
                    && serverPlayer.getRespawnDimension().equals(level().dimension())
                    && serverPlayer.getRespawnPosition() != null
                    && serverPlayer.getRespawnPosition().distSqr(pos) <= 2500.0D) return true;
        }
        return false;
    }
    @Override public boolean onClimbable() { return horizontalCollision && getAgeDays() <= 9; }
    public boolean protectsPlayer() { return getAgeDays() < 10; }
    public int getAgeDays() { return entityData.get(AGE_DAYS); }
    public void setAgeDays(int days) { entityData.set(AGE_DAYS, Math.max(1, days)); }
    public float getGrowthScale() {
        // Daily scale curve: days 1-5 small, 6-9 medium, day 10 reaches the full colossus.
        final float[] dailyScale = {0.22F, 0.28F, 0.34F, 0.40F, 0.46F,
                0.70F, 1.10F, 1.65F, 2.50F, 6.70F};
        int day = Math.max(1, getAgeDays());
        return dailyScale[Math.min(day, dailyScale.length) - 1];
    }

    public GrowthStage getGrowthStage() { return GrowthStage.forDay(getAgeDays()); }
    public int getBehaviorState() { return entityData.get(BEHAVIOR_STATE); }
    public void setBehaviorState(int state) { entityData.set(BEHAVIOR_STATE, Math.max(0,state)); }
    public boolean isGrabbing() { return entityData.get(GRABBING); }
    public void setModelAnimation(String animation, int holdTicks) {
        if (level().isClientSide) return;
        entityData.set(MODEL_ANIMATION, animation);
        entityData.set(ANIMATION_START_TICK, tickCount);
        animationHoldUntil = tickCount + Math.max(0, holdTicks);
    }
    public String getModelAnimation() { return entityData.get(MODEL_ANIMATION); }
    public int getAnimationStartTick() { return entityData.get(ANIMATION_START_TICK); }
    public float getColorProgress() {
        return Math.min(1.0F, entityData.get(COLOR_TICKS) / (float) COLOR_RECOVERY_TICKS);
    }
    public void setGrabbing(boolean value) { entityData.set(GRABBING,value); }
    public ParasiteMemory memory() { return memory; }
    @Override public void handleEntityEvent(byte id) { if (id == 4) setGrabbing(true); else super.handleEntityEvent(id); }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("GrowthDays", getAgeDays());
        tag.putInt("BehaviorState", getBehaviorState());
        tag.putInt("ColorRecoveryTicks", entityData.get(COLOR_TICKS));
        tag.putString("ModelAnimation", getModelAnimation());
        tag.putInt("AnimationStartTick", getAnimationStartTick());
        tag.putInt("AnimationHoldRemaining", Math.max(0, animationHoldUntil - tickCount));
        tag.putLong("LastGrowthDay", lastGrowthDay); tag.putInt("TentacleCooldown",tentacleCooldown); tag.putInt("GrabTicks",grabTicks); tag.putInt("GrabbedEntityId",grabbedEntityId); tag.putBoolean("SwordAwakened",getPersistentData().getBoolean("SwordAwakened")); memory.save(tag);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("GrowthDays")) setAgeDays(tag.getInt("GrowthDays"));
        if (tag.contains("BehaviorState")) setBehaviorState(tag.getInt("BehaviorState"));
        if (tag.contains("ColorRecoveryTicks")) entityData.set(COLOR_TICKS, tag.getInt("ColorRecoveryTicks"));
        if (tag.contains("ModelAnimation")) entityData.set(MODEL_ANIMATION, tag.getString("ModelAnimation"));
        if (tag.contains("AnimationStartTick")) entityData.set(ANIMATION_START_TICK, tag.getInt("AnimationStartTick"));
        animationHoldUntil = tickCount + tag.getInt("AnimationHoldRemaining");
        lastGrowthDay = tag.getLong("LastGrowthDay"); tentacleCooldown=tag.getInt("TentacleCooldown"); grabTicks=tag.getInt("GrabTicks"); grabbedEntityId=tag.getInt("GrabbedEntityId"); getPersistentData().putBoolean("SwordAwakened",tag.getBoolean("SwordAwakened")); memory.load(tag); refreshDimensions();
    }
}
