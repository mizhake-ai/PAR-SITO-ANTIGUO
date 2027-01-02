package com.parasitoantiguo.entity;

import com.parasitoantiguo.ai.ParasiteHuntGoal;
import com.parasitoantiguo.ai.ParasiteMemory;
import com.parasitoantiguo.growth.GrowthStage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.DustParticleOptions;
import org.joml.Vector3f;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.phys.Vec3;

public class ParasiteEntity extends net.minecraft.world.entity.monster.Monster {
    private static final EntityDataAccessor<Integer> AGE_DAYS =
            SynchedEntityData.defineId(ParasiteEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> BEHAVIOR_STATE =
            SynchedEntityData.defineId(ParasiteEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> GRABBING =
            SynchedEntityData.defineId(ParasiteEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> COLOR_TICKS =
            SynchedEntityData.defineId(ParasiteEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<String> MODEL_ANIMATION =
            SynchedEntityData.defineId(ParasiteEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> ANIMATION_START_TICK =
            SynchedEntityData.defineId(ParasiteEntity.class, EntityDataSerializers.INT);

    private static final int COLOR_RECOVERY_TICKS = 1200;
    private static final String[] ATTACK_ANIMATIONS = {
            "att_battle_1_01",
            "att_battle_2_start",
            "att_battle_3_01", "att_battle_3_02", "att_battle_3_03",
            "att_battle_4_start",
            "att_battle_5_01", "att_battle_5_02", "att_battle_5_03",
            "att_battle_6_01", "att_battle_6_02", "att_battle_6_03",
            "att_battle_7_01", "att_battle_7_02",
            "att_battle_8_01", "att_battle_8_02", "att_battle_8_03",
            "att_battle_9_01", "att_battle_9_02", "att_battle_9_03", "att_battle_9_04",
            "att_battle_9_05", "att_battle_9_06", "att_battle_9_07",
            "att_battle_11_01", "att_battle_12_01"
    };
    // Exact durations of the source GLB clips, expressed in Minecraft ticks.
    private static final int[] ATTACK_DURATION_TICKS = {
            61, 30, 30, 27, 40, 40, 30, 16, 50, 30, 61, 27,
            40, 40, 30, 50, 34, 40, 29, 20, 20, 77, 47, 36, 24, 24
    };

    private final ParasiteMemory memory = new ParasiteMemory();
    private long lastGrowthDay = Long.MIN_VALUE;
    private int animationHoldUntil;
    private int tentacleCooldown;
    private int grabTicks;
    private int grabbedEntityId = -1;

    public ParasiteEntity(EntityType<? extends net.minecraft.world.entity.monster.Monster> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 1024.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.30D)
                .add(Attributes.ATTACK_DAMAGE, 5.0D)
                .add(Attributes.FOLLOW_RANGE, 64.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.85D)
                .add(Attributes.ARMOR, 12.0D);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(AGE_DAYS, 1);
        entityData.define(BEHAVIOR_STATE, 0);
        entityData.define(GRABBING, false);
        entityData.define(COLOR_TICKS, 0);
        entityData.define(MODEL_ANIMATION, "idle_normal_1");
        entityData.define(ANIMATION_START_TICK, 0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.2D, true) {
            @Override
            protected double getAttackReachSqr(LivingEntity target) {
                // The GLB becomes enormous, but its visual size must never turn into remote melee damage.
                double reach = 2.35D + Math.min(1.35D, getGrowthScale() * 0.20D)
                        + target.getBbWidth() * 0.25D;
                return reach * reach;
            }
        });
        goalSelector.addGoal(7, new WaterAvoidingRandomStrollGoal(this, 0.75D));
        goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new ParasiteHuntGoal(this));
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        // Match the visible GLB after its 0.01 unit conversion in the renderer.
        float scale = getGrowthScale();
        return EntityDimensions.scalable(5.1F * scale, 3.2F * scale);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) return;

        if (tickCount % 10 == 0 && entityData.get(COLOR_TICKS) < COLOR_RECOVERY_TICKS) {
            entityData.set(COLOR_TICKS, Math.min(COLOR_RECOVERY_TICKS, entityData.get(COLOR_TICKS) + 10));
        }

        if (level() instanceof ServerLevel server) {
            long day = server.getDayTime() / 24000L;
            if (lastGrowthDay == Long.MIN_VALUE) {
                lastGrowthDay = day;
            } else if (day > lastGrowthDay) {
                setAgeDays(getAgeDays() + (int) Math.min(day - lastGrowthDay, 365));
                lastGrowthDay = day;
                refreshDimensions();
            }
        }

        if (tentacleCooldown > 0) tentacleCooldown--;
        updateRegeneration();

        if (getAgeDays() >= 10 && tickCount % 30 == 0) {
            frenzyPulse();
        }

        sensoryScan();
        redirectHostileAggro();

        boolean fleeing = fleeFromGolems();
        LivingEntity target = fleeing ? null : getTarget();
        if (fleeing) {
            setBehaviorState(4);
        } else if (target != null && target.isAlive()) {
            getLookControl().setLookAt(target, 30.0F, 30.0F);
            double distance = distanceToSqr(target);
            setBehaviorState(distance > 25.0D ? 1 : 2);

            // The colossus can grab only visible prey at close range.
            if (getAgeDays() >= 10 && distance <= 10.0D && tentacleCooldown == 0
                    && grabTicks == 0 && hasLineOfSight(target)) {
                beginGrab(target);
            }
        } else {
            setBehaviorState(memory.hasRecentTrail(level().getGameTime(), 2400) ? 3 : 0);
            if (memory.hasRecentTrail(level().getGameTime(), 660)) {
                BlockPos last = memory.lastKnown();
                getNavigation().moveTo(last.getX() + 0.5D, last.getY(), last.getZ() + 0.5D, 0.75D);
            } else {
                memory.clearTrail();
            }
        }

        if (grabTicks > 0) updateGrab();
        emitGroundMovementEffects();
        emitBloodTrail();
        updateModelAnimation();
    }

    /**
     * Dust begins subtly on day six. From day eight onward, moving feet
     * disturb the actual surface block as the creature grows.
     */
    private void updateRegeneration() {
        if (!(level() instanceof ServerLevel) || isDeadOrDying() || tickCount % 20 != 0) return;
        var data = getPersistentData();
        if (data.getBoolean("SwordRegenerationDisabled")) return;
        if (getHealth() >= getMaxHealth()) return;
        boolean slowed = data.getLong("IronSwordSlowUntil") > level().getGameTime();
        heal(slowed ? 0.15F : 1.0F);
    }

    private void emitBloodTrail() {
        if (!(level() instanceof ServerLevel server) || isDeadOrDying()) return;
        boolean moving = getDeltaMovement().horizontalDistanceSqr() > 0.0025D;
        if (!moving || tickCount % 8 != 0) return;
        DustParticleOptions blood = new DustParticleOptions(new Vector3f(0.48F, 0.015F, 0.025F), 1.15F);
        double width = Math.max(0.25D, Math.min(1.8D, getBbWidth() * 0.22D));
        server.sendParticles(blood, getX(), getY() + 0.08D, getZ(), 3, width, 0.025D, width, 0.005D);
        if (getAgeDays() >= 6 && tickCount % 16 == 0) {
            server.sendParticles(blood, getX(), getY() + 0.15D, getZ(), 2, width * 0.7D, 0.12D, width * 0.7D, 0.012D);
        }
    }

    private void emitGroundMovementEffects() {
        int day = getAgeDays();
        if (day < 6 || !(level() instanceof ServerLevel server)) return;
        boolean moving = getDeltaMovement().horizontalDistanceSqr() > 0.001D;
        if (!moving && tickCount % 60 != 0) return;

        if (tickCount % (day >= 10 ? 8 : 14) == 0) {
            int dustCount = Math.min(10, day - 4);
            double spread = Math.max(0.18D, Math.min(2.0D, getBbWidth() * 0.18D));
            server.sendParticles(ParticleTypes.CLOUD, getX(), getY() + 0.04D, getZ(),
                    dustCount, spread, 0.04D, spread, 0.015D + day * 0.002D);
        }

        if (day >= 8 && moving && tickCount % (day >= 10 ? 6 : 12) == 0) {
            BlockPos groundPos = blockPosition().below();
            var groundState = level().getBlockState(groundPos);
            if (!groundState.isAir() && groundState.getFluidState().isEmpty()) {
                int debris = Math.min(14, (day - 6) * 2);
                server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, groundState),
                        getX(), getY() + 0.06D, getZ(), debris,
                        Math.max(0.12D, getBbWidth() * 0.16D), 0.08D,
                        Math.max(0.12D, getBbWidth() * 0.16D), 0.08D);
            }
        }
    }

    /**
     * Hatchlings avoid iron golems instead of trying to fight them.
     * Navigation follows a ground destination; there is no artificial upward
     * velocity, which previously made the creature hover against obstacles.
     */
    private boolean fleeFromGolems() {
        if (getAgeDays() > 5) return false;

        IronGolem golem = level().getEntitiesOfClass(IronGolem.class,
                        getBoundingBox().inflate(12.0D),
                        candidate -> candidate.isAlive() && hasLineOfSight(candidate))
                .stream()
                .min((a, b) -> Double.compare(distanceToSqr(a), distanceToSqr(b)))
                .orElse(null);
        if (golem == null) return false;

        setTarget(null);
        if (tickCount % 10 == 0) {
            Vec3 away = position().subtract(golem.position());
            if (away.lengthSqr() < 0.001D) away = new Vec3(1.0D, 0.0D, 0.0D);
            away = away.normalize();
            double escapeDistance = 10.0D;
            double x = getX() + away.x * escapeDistance;
            double z = getZ() + away.z * escapeDistance;
            BlockPos destination = BlockPos.containing(x, getY(), z);
            if (level().getBlockState(destination).isSolid()) destination = destination.above();
            getNavigation().moveTo(destination.getX() + 0.5D, destination.getY(),
                    destination.getZ() + 0.5D, 1.35D);
        }
        return true;
    }

    private void sensoryScan() {
        if (tickCount % 10 != 0) return;
        Player player = level().players().stream()
                .filter(p -> !p.isCreative() && !p.isSpectator())
                .min((a, b) -> Double.compare(distanceToSqr(a), distanceToSqr(b)))
                .orElse(null);
        if (player == null) {
            memory.clearTrail();
            return;
        }

        double distance = distanceToSqr(player);
        double range = getGrowthStage().detectionRange();
        boolean quietSneaking = player.isCrouching() && distance > 36.0D;
        boolean noisy = player.isSprinting() || player.isFallFlying()
                || player.getDeltaMovement().horizontalDistanceSqr() > 0.025D;

        // Blind creature: close physical contact or sound only. No visual line-of-sight sensing.
        if (!quietSneaking && (distance <= 1.0D || distance < 36.0D || noisy && distance < range * range)) {
            memory.hear(player, level().getGameTime());
        }
    }

    private void redirectHostileAggro() {
        if (getAgeDays() >= 10 || tickCount % 20 != 0) return;
        double range = Math.max(32.0D, getGrowthStage().detectionRange());
        for (Mob hostile : level().getEntitiesOfClass(Mob.class, getBoundingBox().inflate(range),
                mob -> mob != this && mob.isAlive() && mob.getTarget() instanceof Player)) {
            Player threatened = (Player) hostile.getTarget();
            if (!threatened.isCreative() && !threatened.isSpectator()
                    && threatened.distanceToSqr(this) <= range * range) {
                hostile.setTarget(this);
                if (getTarget() == null || !getTarget().isAlive()) setTarget(hostile);
            }
        }
    }

    private void beginGrab(LivingEntity target) {
        if (target instanceof Player && getAgeDays() < 10) return;
        grabbedEntityId = target.getId();
        grabTicks = 34;
        tentacleCooldown = 120;
        setGrabbing(true);
        level().broadcastEntityEvent(this, (byte) 4);
        if (getAgeDays() >= 10) {
            setModelAnimation("att_battle_10_01", 95);
        }
    }

    private void updateGrab() {
        net.minecraft.world.entity.Entity entity = level().getEntity(grabbedEntityId);
        if (!(entity instanceof LivingEntity prey) || !prey.isAlive()
                || distanceToSqr(prey) > 36.0D) {
            grabTicks = 0;
            setGrabbing(false);
            grabbedEntityId = -1;
            return;
        }

        Vec3 mouth = position().add(0.0D, Math.max(0.8D, getBbHeight() * 0.58D), 0.0D);
        Vec3 towardMouth = mouth.subtract(prey.position());
        Vec3 pull = towardMouth.lengthSqr() < 0.001D
                ? Vec3.ZERO : towardMouth.normalize().scale(0.18D);
        prey.setDeltaMovement(prey.getDeltaMovement().scale(0.50D).add(pull).add(0.0D, 0.09D, 0.0D));
        prey.hurtMarked = true;

        if (grabTicks == 12) {
            prey.hurt(damageSources().mobAttack(this), getAgeDays() >= 10 ? 22.0F : 8.0F);
        }
        if (grabTicks == 1) {
            prey.setDeltaMovement(prey.getDeltaMovement().add(0.0D, 0.18D, 0.0D));
        }

        grabTicks--;
        if (grabTicks <= 0) {
            setGrabbing(false);
            grabbedEntityId = -1;
        }
    }

    private void updateModelAnimation() {
        String current = getModelAnimation();

        if (isDeadOrDying()) {
            if (!"dead_1".equals(current) && !"dead_1_loop".equals(current)) {
                setModelAnimation("dead_1", 59);
                return;
            }
        }

        if (isLockedAnimation(current)) {
            if (tickCount < animationHoldUntil) return;
            switch (current) {
                case "att_battle_2_start" -> {
                    setModelAnimation("att_battle_2_loop", 42);
                    return;
                }
                case "att_battle_2_loop" -> {
                    setModelAnimation("att_battle_2_end", 28);
                    return;
                }
                case "att_battle_4_start" -> {
                    setModelAnimation("att_battle_4_loop", 40);
                    return;
                }
                case "att_battle_4_loop" -> {
                    setModelAnimation("att_battle_4_end", 53);
                    return;
                }
                case "dmg_critical_start_1" -> {
                    setModelAnimation("dmg_critical_loop_1", 34);
                    return;
                }
                case "dmg_critical_loop_1" -> {
                    setModelAnimation("dmg_critical_end_1", 27);
                    return;
                }
                case "dead_1" -> {
                    setModelAnimation("dead_1_loop", 200);
                    return;
                }
                default -> {
                    // A completed one-shot falls through to its next locomotion state.
                }
            }
        }

        boolean moving = getDeltaMovement().horizontalDistanceSqr() > 0.0025D;
        String desired;
        LivingEntity target = getTarget();
        if (target != null && target.isAlive()) {
            if (!moving) {
                double dx = target.getX() - getX();
                double dz = target.getZ() - getZ();
                float targetYaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0F;
                float yawDifference = Mth.wrapDegrees(targetYaw - getYRot());
                if (Math.abs(yawDifference) > 30.0F) {
                    desired = yawDifference > 0.0F ? "turn_r_1" : "turn_l_1";
                    if (!desired.equals(current)) {
                        setModelAnimation(desired, 28);
                        return;
                    }
                }
            }
            desired = moving ? "run_battle_1" : "idle_battle_1";
        } else {
            desired = moving ? "walk_normal_1" : "idle_normal_1";
        }

        if (!desired.equals(getModelAnimation())) setModelAnimation(desired, 0);
    }

    private static boolean isLockedAnimation(String animation) {
        return animation.startsWith("att_") || animation.startsWith("dmg_") || animation.startsWith("dead_");
    }

    @Override
    public boolean doHurtTarget(net.minecraft.world.entity.Entity target) {
        String current = getModelAnimation();
        if ((current.startsWith("att_") || current.startsWith("dmg_")) && tickCount < animationHoldUntil) {
            return false;
        }

        var attackAttribute = getAttribute(Attributes.ATTACK_DAMAGE);
        double previousDamage = attackAttribute == null ? 5.0D : attackAttribute.getBaseValue();
        if (attackAttribute != null) attackAttribute.setBaseValue(4.0D + random.nextInt(3));
        boolean hit = super.doHurtTarget(target);
        if (attackAttribute != null) attackAttribute.setBaseValue(previousDamage);
        if (hit && !level().isClientSide) {
            int index = random.nextInt(ATTACK_ANIMATIONS.length);
            String animation = ATTACK_ANIMATIONS[index];
            int duration = ATTACK_DURATION_TICKS[index];

            if (getAgeDays() >= 10 && random.nextFloat() < 0.18F) {
                animation = "att_battle_10_01";
                duration = 95;
            }
            setModelAnimation(animation, duration);
            if (target instanceof LivingEntity living && level() instanceof ServerLevel server) {
                DustParticleOptions blood = new DustParticleOptions(new Vector3f(0.62F, 0.01F, 0.02F), 1.35F);
                server.sendParticles(blood, living.getX(), living.getY() + living.getBbHeight() * 0.55D,
                        living.getZ(), 12, 0.35D, 0.35D, 0.35D, 0.035D);
            }
        }
        return hit;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt && !level().isClientSide && !isDeadOrDying()) {
            if (source.getEntity() instanceof LivingEntity attacker
                    && (!(attacker instanceof Player) || getAgeDays() >= 10)
                    && !(attacker instanceof IronGolem && getAgeDays() <= 5)) {
                setTarget(attacker);
            }
            if (level() instanceof ServerLevel server) {
                DustParticleOptions blood = new DustParticleOptions(new Vector3f(0.62F, 0.01F, 0.02F), 1.4F);
                server.sendParticles(blood, getX(), getY() + getBbHeight() * 0.48D, getZ(),
                        16, Math.max(0.25D, getBbWidth() * 0.18D), 0.35D,
                        Math.max(0.25D, getBbWidth() * 0.18D), 0.045D);
            }
            String animation = getModelAnimation();
            if (!animation.startsWith("att_") && !animation.startsWith("dead_")) {
                setModelAnimation("dmg_critical_start_1", 24);
            }
        }
        return hurt;
    }

    private void frenzyPulse() {
        if (!(level() instanceof ServerLevel server)
                || !level().getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING)) {
            return;
        }

        Vec3 forward = getLookAngle().multiply(1.0D, 0.0D, 1.0D);
        if (forward.lengthSqr() < 0.001D) forward = new Vec3(0.0D, 0.0D, 1.0D);
        forward = forward.normalize();
        BlockPos center = blockPosition().offset(
                Mth.floor(forward.x * 2.0D), 0, Mth.floor(forward.z * 2.0D));

        server.sendParticles(net.minecraft.core.particles.ParticleTypes.CLOUD,
                getX(), getY() + 0.5D, getZ(), 24, 2.0D, 0.5D, 2.0D, 0.06D);

        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-2, -1, -2), center.offset(2, 3, 2))) {
            var state = level().getBlockState(pos);
            if (state.isAir() || state.getDestroySpeed(level(), pos) < 0.0F || isProtectedBlock(pos, state)) continue;
            level().destroyBlock(pos, true, this);
        }
    }

    private boolean isProtectedBlock(BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
        if (state.getBlock() instanceof BedBlock) return true;
        if (!(state.getBlock() instanceof ChestBlock)) return false;
        for (Player player : level().players()) {
            if (player instanceof ServerPlayer serverPlayer
                    && serverPlayer.getRespawnDimension().equals(level().dimension())
                    && serverPlayer.getRespawnPosition() != null
                    && serverPlayer.getRespawnPosition().distSqr(pos) <= 2500.0D) {
                return true;
            }
        }
        return false;
    }

    public void onPreyKilled(LivingEntity prey) {
        if (prey == this || prey instanceof Player) return;
        heal(Math.min(8.0F, getMaxHealth() - getHealth()));
        if (level() instanceof ServerLevel server) {
            server.sendParticles(net.minecraft.core.particles.ParticleTypes.CRIMSON_SPORE,
                    prey.getX(), prey.getY() + prey.getBbHeight() * 0.5D, prey.getZ(),
                    18, 0.35D, 0.35D, 0.35D, 0.02D);
        }
    }

    public static boolean isDominantThan(ParasiteEntity first, ParasiteEntity second) {
        if (first.getAgeDays() != second.getAgeDays()) return first.getAgeDays() > second.getAgeDays();
        if (Float.compare(first.getHealth(), second.getHealth()) != 0) return first.getHealth() > second.getHealth();
        return first.getId() < second.getId();
    }

    @Override
    public boolean onClimbable() {
        // No generic wall-climbing: the previous collision-based flag made
        // large hitboxes stick to walls and appear to levitate.
        return false;
    }

    public boolean protectsPlayer() { return getAgeDays() < 10; }
    public int getAgeDays() { return entityData.get(AGE_DAYS); }

    public void setAgeDays(int days) {
        entityData.set(AGE_DAYS, Math.max(1, days));
        var damage = getAttribute(Attributes.ATTACK_DAMAGE);
        if (damage != null) {
            // Older specimens have a clear advantage when several parasites fight.
            damage.setBaseValue(5.0D);
        }
        refreshDimensions();
    }

    public float getGrowthScale() {
        // The same rig and mesh grow each day; day ten is the first full colossus day.
        final float[] dailyScale = {
                0.22F, 0.28F, 0.34F, 0.40F, 0.46F,
                0.70F, 1.10F, 1.65F, 2.50F, 6.70F
        };
        int day = Math.max(1, getAgeDays());
        return dailyScale[Math.min(day, dailyScale.length) - 1];
    }

    public GrowthStage getGrowthStage() { return GrowthStage.forDay(getAgeDays()); }
    public int getBehaviorState() { return entityData.get(BEHAVIOR_STATE); }
    public void setBehaviorState(int state) { entityData.set(BEHAVIOR_STATE, Math.max(0, state)); }
    public boolean isGrabbing() { return entityData.get(GRABBING); }
    public void setGrabbing(boolean value) { entityData.set(GRABBING, value); }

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
    public ParasiteMemory memory() { return memory; }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == 4) setGrabbing(true);
        else super.handleEntityEvent(id);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("GrowthDays", getAgeDays());
        tag.putInt("BehaviorState", getBehaviorState());
        tag.putInt("ColorRecoveryTicks", entityData.get(COLOR_TICKS));
        tag.putString("ModelAnimation", getModelAnimation());
        tag.putInt("AnimationStartTick", getAnimationStartTick());
        tag.putInt("AnimationHoldRemaining", Math.max(0, animationHoldUntil - tickCount));
        tag.putLong("LastGrowthDay", lastGrowthDay);
        tag.putInt("TentacleCooldown", tentacleCooldown);
        tag.putInt("GrabTicks", grabTicks);
        tag.putInt("GrabbedEntityId", grabbedEntityId);
        tag.putBoolean("SwordAwakened", getPersistentData().getBoolean("SwordAwakened"));
        memory.save(tag);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("GrowthDays")) setAgeDays(tag.getInt("GrowthDays"));
        if (tag.contains("BehaviorState")) setBehaviorState(tag.getInt("BehaviorState"));
        if (tag.contains("ColorRecoveryTicks")) entityData.set(COLOR_TICKS, tag.getInt("ColorRecoveryTicks"));
        if (tag.contains("ModelAnimation")) entityData.set(MODEL_ANIMATION, tag.getString("ModelAnimation"));
        if (tag.contains("AnimationStartTick")) entityData.set(ANIMATION_START_TICK, tag.getInt("AnimationStartTick"));
        animationHoldUntil = tickCount + tag.getInt("AnimationHoldRemaining");
        lastGrowthDay = tag.getLong("LastGrowthDay");
        tentacleCooldown = tag.getInt("TentacleCooldown");
        grabTicks = tag.getInt("GrabTicks");
        grabbedEntityId = tag.getInt("GrabbedEntityId");
        getPersistentData().putBoolean("SwordAwakened", tag.getBoolean("SwordAwakened"));
        memory.load(tag);
        refreshDimensions();
    }
}
