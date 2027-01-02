package com.parasitoantiguo.event;

import com.parasitoantiguo.ParasitoAntiguo;
import com.parasitoantiguo.entity.ParasiteEntity;
import com.parasitoantiguo.item.OfferingItem;
import com.parasitoantiguo.registry.ModEntities;
import com.parasitoantiguo.registry.ModItems;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.BlockPos;
import org.joml.Vector3f;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = ParasitoAntiguo.MOD_ID)
public final class WorldEvents {
    private static final String INFECTED = "ParasitoAntiguoInfected";
    private static final String HATCH_AT = "ParasitoAntiguoHatchAt";
    private static final String EGG_CREATED = "ParasitoAntiguoEggCreated";
    private static final String PIG_DIG_STARTED = "ParasitoAntiguoPigDigStarted";
    private static final String PIG_DIG_BULB = "ParasitoAntiguoPigDigBulb";
    private static final String PIG_DIG_DONE = "ParasitoAntiguoPigDigDone";
    private WorldEvents() {}

    @SubscribeEvent public static void infectPig(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getTarget() instanceof Pig pig) || event.getLevel().isClientSide) return;
        ItemStack held = event.getItemStack();
        if (!held.is(ModItems.DARK_BULB.get())) return;
        pig.getPersistentData().putBoolean(INFECTED, true);
        pig.getPersistentData().putLong(HATCH_AT, event.getLevel().getGameTime() + 24000L);
        if (!event.getEntity().getAbilities().instabuild) held.shrink(1);
        event.getLevel().playSound(null, pig.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.NEUTRAL, 0.7F, 0.65F);
        event.setCanceled(true);
    }

    @SubscribeEvent public static void interactEgg(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getTarget() instanceof Pig || event.getTarget() instanceof net.minecraft.world.entity.animal.goat.Goat || event.getTarget() instanceof net.minecraft.world.entity.animal.horse.Llama || event.getTarget() instanceof net.minecraft.world.entity.animal.camel.Camel)) return;
        if (event.getLevel().isClientSide || !event.getItemStack().is(ModItems.PARASITE_EGG.get())) return;
        LivingEntity animal = (LivingEntity) event.getTarget();
        animal.getPersistentData().putBoolean("ParasitoAntiguoEggCarrier", true);
        animal.getPersistentData().putLong("ParasitoAntiguoEggAt", event.getLevel().getGameTime());
        if (!event.getEntity().getAbilities().instabuild) event.getItemStack().shrink(1);
        event.setCanceled(true);
    }

    @SubscribeEvent public static void playerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.player.level().isClientSide || !(event.player.level() instanceof ServerLevel level)) return;
        Player player = event.player;
        ParasiteEntity guard = level.getEntitiesOfClass(ParasiteEntity.class, player.getBoundingBox().inflate(64)).stream().filter(ParasiteEntity::protectsPlayer).findFirst().orElse(null);
        if (guard != null && !player.getAbilities().invulnerable && player.fallDistance > 7.0F) {
            player.fallDistance = 0; player.setDeltaMovement(0, 0, 0);
            player.teleportTo(guard.getX(), guard.getY()+1.0D, guard.getZ()); player.hurtMarked = true;
            level.playSound(null, player.blockPosition(), SoundEvents.PHANTOM_FLAP, SoundSource.PLAYERS, 0.7F, 0.6F);
        }
    }

    /**
     * A pig occasionally digs up the bulb only while the nearby player is
     * visibly watching it. Looking away cancels the observed event.
     */
    private static void processObservedPigDigging(Player player, Pig pig, ServerLevel level) {
        var data = pig.getPersistentData();
        if (data.getBoolean(PIG_DIG_DONE)) return;

        boolean watching = player.distanceToSqr(pig) <= 24.0D * 24.0D
                && player.hasLineOfSight(pig)
                && player.getLookAngle().dot(pig.getEyePosition().subtract(player.getEyePosition()).normalize()) > 0.985D;

        if (!data.contains(PIG_DIG_STARTED)) {
            if (!watching || player.getRandom().nextInt(200) != 0) return;
            data.putLong(PIG_DIG_STARTED, level.getGameTime());
            level.playSound(null, pig.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.NEUTRAL, 0.8F, 0.55F);
            level.sendParticles(ParticleTypes.CLOUD, pig.getX(), pig.getY() + 0.05D, pig.getZ(), 5, 0.22D, 0.05D, 0.22D, 0.01D);
            return;
        }

        if (!watching) {
            discardTemporaryBulbs(pig);
            data.remove(PIG_DIG_STARTED);
            data.remove(PIG_DIG_BULB);
            return;
        }

        long elapsed = level.getGameTime() - data.getLong(PIG_DIG_STARTED);
        if (elapsed >= 40L && !data.getBoolean(PIG_DIG_BULB)) {
            ItemEntity bulb = new ItemEntity(level, pig.getX(), pig.getY() + 0.08D, pig.getZ(),
                    new ItemStack(ModItems.DARK_BULB.get()));
            bulb.setPickUpDelay(32767);
            bulb.getPersistentData().putBoolean("ParasitoAntiguoTemporaryPigBulb", true);
            level.addFreshEntity(bulb);
            data.putBoolean(PIG_DIG_BULB, true);
            level.playSound(null, pig.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.NEUTRAL, 0.65F, 0.8F);
            level.sendParticles(ParticleTypes.CRIMSON_SPORE, pig.getX(), pig.getY() + 0.2D, pig.getZ(), 8, 0.18D, 0.08D, 0.18D, 0.01D);
        }

        if (elapsed >= 100L) {
            discardTemporaryBulbs(pig);
            data.putBoolean(PIG_DIG_DONE, true);
            data.putBoolean(INFECTED, true);
            data.putLong(HATCH_AT, level.getGameTime() + 24000L);
            data.remove(PIG_DIG_STARTED);
            data.remove(PIG_DIG_BULB);
            level.playSound(null, pig.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.NEUTRAL, 0.9F, 0.45F);
        }
    }

    private static void discardTemporaryBulbs(Pig pig) {
        pig.level().getEntitiesOfClass(ItemEntity.class, pig.getBoundingBox().inflate(2.0D),
                item -> item.getPersistentData().getBoolean("ParasitoAntiguoTemporaryPigBulb"))
                .forEach(Entity::discard);
    }

    @SubscribeEvent public static void pigDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof Pig pig) || !(pig.level() instanceof ServerLevel level)) return;
        if (!pig.getPersistentData().getBoolean(INFECTED)) return;
        ParasiteEntity parasite = ModEntities.PARASITE.get().create(level);
        if (parasite != null) { parasite.moveTo(pig.getX(), pig.getY(), pig.getZ(), pig.getYRot(), 0); level.addFreshEntity(parasite); }
        level.sendParticles(ParticleTypes.DAMAGE_INDICATOR, pig.getX(), pig.getY()+0.6, pig.getZ(), 36, 0.7, 0.5, 0.7, 0.15);
        level.playSound(null, pig.blockPosition(), SoundEvents.ZOMBIE_INFECT, SoundSource.HOSTILE, 1.0F, 0.65F);
    }

    @SubscribeEvent public static void parasiteDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ParasiteEntity parasite)
                || !(parasite.level() instanceof ServerLevel level)) return;
        if (parasite.getPersistentData().getBoolean("ParasitoAntiguoPustuleCreated")) return;
        parasite.getPersistentData().putBoolean("ParasitoAntiguoPustuleCreated", true);

        // Every life stage leaves the same infectious pustule; age no longer changes the drop.
        ItemEntity pustule = new ItemEntity(level, parasite.getX(), parasite.getY() + 0.18D,
                parasite.getZ(), new ItemStack(ModItems.BLACK_COCOON.get()));
        pustule.setPickUpDelay(10);
        pustule.setInvulnerable(true);
        pustule.getPersistentData().putBoolean("ParasitoAntiguoInfectiousPustule", true);
        level.addFreshEntity(pustule);

        DustParticleOptions blood = new DustParticleOptions(new Vector3f(0.58F, 0.005F, 0.018F), 1.8F);
        level.sendParticles(blood, parasite.getX(), parasite.getY() + parasite.getBbHeight() * 0.45D,
                parasite.getZ(), 36, Math.max(0.35D, parasite.getBbWidth() * 0.16D),
                0.35D, Math.max(0.35D, parasite.getBbWidth() * 0.16D), 0.055D);
        level.sendParticles(ParticleTypes.CRIMSON_SPORE, parasite.getX(), parasite.getY(),
                parasite.getZ(), 32, 0.55D, 0.35D, 0.55D, 0.02D);
    }

    @SubscribeEvent public static void protectPlayer(LivingHurtEvent event) {
        if (!(event.getEntity() instanceof Player player) || !(player.level() instanceof ServerLevel level) || event.getSource().getEntity() == null) return;
        Entity attacker = event.getSource().getEntity();
        ParasiteEntity guard = level.getEntitiesOfClass(ParasiteEntity.class, player.getBoundingBox().inflate(64)).stream().filter(ParasiteEntity::protectsPlayer).findFirst().orElse(null);
        if (guard == null || !(attacker instanceof LivingEntity living)) return;
        event.setAmount(0.0F); guard.setTarget(living); guard.getNavigation().moveTo(living, 1.35D);
    }

    @SubscribeEvent public static void bossSwordGate(LivingHurtEvent event) {
        if (!(event.getEntity() instanceof ParasiteEntity parasite) || parasite.getAgeDays() < 10) return;
        Entity attacker = event.getSource().getEntity();
        var data = parasite.getPersistentData();

        // Una vez que una espada de diamante/netherita lo hiere, la regeneración queda anulada.
        if (attacker instanceof Player player && player.getMainHandItem().getItem() instanceof SwordItem sword) {
            if (sword.getTier() == Tiers.DIAMOND || sword.getTier() == Tiers.NETHERITE) {
                data.putBoolean("SwordAware", true);
                data.putBoolean("SwordRegenerationDisabled", true);
                data.putBoolean("SwordAwakened", true);
                parasite.setTarget(player);
                event.setAmount(event.getAmount() * 1.35F);
                if (parasite.level() instanceof ServerLevel level) {
                    DustParticleOptions blood = new DustParticleOptions(new Vector3f(0.72F, 0.005F, 0.015F), 1.6F);
                    level.sendParticles(blood, parasite.getX(), parasite.getY() + parasite.getBbHeight() * 0.5D,
                            parasite.getZ(), 24, Math.max(0.35D, parasite.getBbWidth() * 0.16D),
                            0.45D, Math.max(0.35D, parasite.getBbWidth() * 0.16D), 0.06D);
                }
                return;
            }

            // Solo aprende al recibir golpes con tres categorías de espada diferentes.
            String learnedKey = null;
            if (sword.getTier() == Tiers.WOOD) learnedKey = "SwordSeenWood";
            else if (sword.getTier() == Tiers.STONE) learnedKey = "SwordSeenStone";
            else if (sword.getTier() == Tiers.IRON) learnedKey = "SwordSeenIron";
            else if (sword.getTier() == Tiers.GOLD) learnedKey = "SwordSeenGold";

            if (learnedKey != null && !data.getBoolean(learnedKey)) {
                data.putBoolean(learnedKey, true);
                int distinct = (data.getBoolean("SwordSeenWood") ? 1 : 0)
                        + (data.getBoolean("SwordSeenStone") ? 1 : 0)
                        + (data.getBoolean("SwordSeenIron") ? 1 : 0)
                        + (data.getBoolean("SwordSeenGold") ? 1 : 0);
                data.putInt("SwordStrikeCount", distinct);
                if (sword.getTier() == Tiers.IRON) {
                    data.putLong("IronSwordSlowUntil", parasite.level().getGameTime() + 240L);
                    event.setAmount(event.getAmount() * 1.25F);
                }
                if (distinct >= 3) {
                    data.putBoolean("SwordAware", true);
                    parasite.setTarget(player);
                }
            } else if (sword.getTier() == Tiers.IRON) {
                data.putLong("IronSwordSlowUntil", parasite.level().getGameTime() + 240L);
                event.setAmount(event.getAmount() * 1.25F);
            }

            if (parasite.level() instanceof ServerLevel level) {
                DustParticleOptions blood = new DustParticleOptions(new Vector3f(0.56F, 0.012F, 0.02F), 1.25F);
                level.sendParticles(blood, parasite.getX(), parasite.getY() + parasite.getBbHeight() * 0.5D,
                        parasite.getZ(), sword.getTier() == Tiers.IRON ? 18 : 10,
                        Math.max(0.25D, parasite.getBbWidth() * 0.12D), 0.3D,
                        Math.max(0.25D, parasite.getBbWidth() * 0.12D), 0.035D);
            }
            return;
        }

        // Otros daños no afectan al parásito hasta que se descubra su vulnerabilidad.
        if (!data.getBoolean("SwordRegenerationDisabled")) event.setAmount(0.0F);
    }

    @SubscribeEvent public static void drawFoodToParasite(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.level.isClientSide
                || !(event.level instanceof ServerLevel level) || level.getGameTime() % 5L != 0L) return;

        for (Entity loaded : level.getAllEntities()) {
            if (!(loaded instanceof ParasiteEntity parasite)) continue;
            if (!parasite.isAlive() || parasite.getAgeDays() >= 10) continue;
            for (ItemEntity dropped : level.getEntitiesOfClass(ItemEntity.class,
                    parasite.getBoundingBox().inflate(8.0D))) {
                OfferingItem.Kind kind = offeringKind(dropped.getItem());
                if (kind == null || parasite.distanceToSqr(dropped) > 64.0D) continue;

                dropped.setPickUpDelay(32767);
                Vec3 mouth = parasite.position().add(0.0D, Math.max(0.7D, parasite.getBbHeight() * 0.58D), 0.0D);
                Vec3 direction = mouth.subtract(dropped.position());
                double distance = direction.length();
                if (distance <= 1.8D) {
                    OfferingItem.consumeOffer(parasite, dropped, kind);
                    level.playSound(null, parasite.blockPosition(), SoundEvents.GENERIC_EAT,
                            SoundSource.HOSTILE, 0.9F, 0.75F + level.random.nextFloat() * 0.25F);
                    level.sendParticles(ParticleTypes.CRIMSON_SPORE, dropped.getX(), dropped.getY(),
                            dropped.getZ(), 8, 0.18D, 0.18D, 0.18D, 0.01D);
                } else if (distance > 0.001D) {
                    dropped.setDeltaMovement(dropped.getDeltaMovement().scale(0.45D)
                            .add(direction.scale(0.13D / distance)));
                    dropped.hurtMarked = true;
                }
            }
        }
    }

    /**
     * Dropped black cocoons attract nearby vanilla animals and are consumed
     * when an animal reaches them. The item remains collectible by players.
     */
    @SubscribeEvent public static void animalsEatCocoons(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.level.isClientSide
                || !(event.level instanceof ServerLevel level) || level.getGameTime() % 5L != 0L) return;

        for (Entity loaded : level.getAllEntities()) {
            if (!(loaded instanceof ItemEntity cocoon) || !cocoon.isAlive()
                    || !cocoon.getItem().is(ModItems.BLACK_COCOON.get())) continue;
            cocoon.setInvulnerable(true);
            cocoon.setUnlimitedLifetime();
            if (cocoon.isInLava()) {
                cocoon.setNoGravity(true);
                BlockPos origin = cocoon.blockPosition();
                BlockPos shore = null;
                double nearest = Double.MAX_VALUE;
                for (int dx = -10; dx <= 10; dx++) {
                    for (int dz = -10; dz <= 10; dz++) {
                        BlockPos candidate = origin.offset(dx, 0, dz);
                        if (!level.getBlockState(candidate).getFluidState().isEmpty()
                                && !level.getBlockState(candidate).isAir()) continue;
                        BlockPos floor = candidate.below();
                        if (!level.getBlockState(floor).isSolidRender(level, floor)) continue;
                        double distance = dx * dx + dz * dz;
                        if (distance < nearest) { nearest = distance; shore = candidate; }
                    }
                }
                if (shore != null && nearest > 0.0D) {
                    Vec3 direction = new Vec3(shore.getX() + 0.5D - cocoon.getX(),
                            0.0D, shore.getZ() + 0.5D - cocoon.getZ()).normalize();
                    cocoon.setDeltaMovement(direction.scale(0.035D).add(0.0D, 0.025D, 0.0D));
                } else {
                    cocoon.setDeltaMovement(0.0D, 0.025D, 0.0D);
                }
                cocoon.hurtMarked = true;
                continue;
            }
            cocoon.setNoGravity(false);
            Animal animal = level.getEntitiesOfClass(Animal.class, cocoon.getBoundingBox().inflate(3.0D),
                            candidate -> candidate.isAlive())
                    .stream().min(java.util.Comparator.comparingDouble(cocoon::distanceToSqr)).orElse(null);
            if (animal == null) {
                if (level.getGameTime() % 40L == 0L) {
                    double angle = level.random.nextDouble() * Math.PI * 2.0D;
                    Vec3 crawl = new Vec3(Math.cos(angle) * 0.025D, 0.0D,
                            Math.sin(angle) * 0.025D);
                    cocoon.setDeltaMovement(cocoon.getDeltaMovement().scale(0.45D).add(crawl));
                    cocoon.hurtMarked = true;
                }
                continue;
            }
            Vec3 toAnimal = animal.position().add(0.0D, animal.getBbHeight() * 0.45D, 0.0D)
                    .subtract(cocoon.position());
            if (toAnimal.lengthSqr() <= 1.8D) {
                cocoon.discard();
                animal.getPersistentData().putBoolean(INFECTED, true);
                animal.getPersistentData().putLong(HATCH_AT, level.getGameTime() + 48000L);
                level.playSound(null, animal.blockPosition(), SoundEvents.GENERIC_EAT,
                        SoundSource.NEUTRAL, 0.7F, 0.8F + level.random.nextFloat() * 0.3F);
                level.sendParticles(ParticleTypes.CRIMSON_SPORE, animal.getX(), animal.getY() + 0.35D,
                        animal.getZ(), 12, 0.25D, 0.2D, 0.25D, 0.015D);
            } else {
                Vec3 pull = toAnimal.normalize().scale(0.055D);
                cocoon.setDeltaMovement(cocoon.getDeltaMovement().scale(0.55D).add(pull));
                cocoon.hurtMarked = true;
            }
        }
    }

    @SubscribeEvent public static void infectedAnimalTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.level.isClientSide
                || !(event.level instanceof ServerLevel level) || level.getGameTime() % 20L != 0L) return;

        // Egg carriers and dropped eggs are processed at world level, not relative to a player.
        // This keeps incubation running when every player leaves the area.
        for (Entity loaded : level.getAllEntities()) {
            if (loaded instanceof LivingEntity carrier
                    && carrier.getPersistentData().getBoolean("ParasitoAntiguoEggCarrier")
                    && level.getGameTime() - carrier.getPersistentData().getLong("ParasitoAntiguoEggAt") >= 18000L) {
                carrier.getPersistentData().remove("ParasitoAntiguoEggCarrier");
                carrier.getPersistentData().remove("ParasitoAntiguoEggAt");
                double x = carrier.getX(), y = carrier.getY() + 0.1D, z = carrier.getZ();
                float yaw = carrier.getYRot();
                carrier.hurt(level.damageSources().generic(), carrier.getHealth() + 1.0F);
                ParasiteEntity hatchling = ModEntities.PARASITE.get().create(level);
                if (hatchling != null) {
                    hatchling.setAgeDays(1);
                    hatchling.moveTo(x, y, z, yaw, 0.0F);
                    level.addFreshEntity(hatchling);
                }
                level.sendParticles(ParticleTypes.DAMAGE_INDICATOR, x, y, z, 24, 0.35D, 0.3D, 0.35D, 0.08D);
            } else if (loaded instanceof ItemEntity item && item.isAlive()
                    && item.getItem().is(ModItems.PARASITE_EGG.get())) {
                long born = item.getPersistentData().getLong("ParasitoEggBorn");
                if (born == 0L) item.getPersistentData().putLong("ParasitoEggBorn", level.getGameTime());
                else if (level.getGameTime() - born >= 18000L) {
                    level.sendParticles(ParticleTypes.SMOKE, item.getX(), item.getY() + 0.2D,
                            item.getZ(), 24, 0.3D, 0.3D, 0.3D, 0.03D);
                    item.discard();
                }
            }
        }

        for (Entity loaded : level.getAllEntities()) {
            if (!(loaded instanceof Animal animal) || !animal.isAlive()
                    || !animal.getPersistentData().getBoolean(INFECTED)) continue;

            long hatchAt = animal.getPersistentData().getLong(HATCH_AT);
            long remaining = Math.max(0L, hatchAt - level.getGameTime());
            // Symptoms intensify as the parasite approaches emergence.
            // This is a staged warning effect; it does not pretend to deform vanilla animal meshes.
            int severity = remaining <= 2400L ? 3 : remaining <= 12000L ? 2 : 1;
            if (level.getGameTime() % 20L == 0L) {
                DustParticleOptions infectedFlesh = new DustParticleOptions(
                        new Vector3f(0.20F, 0.015F, 0.24F), 1.15F + severity * 0.18F);
                double bodyY = animal.getY() + animal.getBbHeight() * 0.48D;
                int spots = 3 + severity * 3;
                level.sendParticles(infectedFlesh, animal.getX(), bodyY, animal.getZ(),
                        spots, animal.getBbWidth() * 0.34D, animal.getBbHeight() * 0.24D,
                        animal.getBbWidth() * 0.34D, 0.008D + severity * 0.002D);
                level.sendParticles(ParticleTypes.CRIMSON_SPORE,
                        animal.getX(), animal.getY() + animal.getBbHeight() * 0.78D, animal.getZ(),
                        2 + severity * 2, 0.16D, 0.12D, 0.16D, 0.006D + severity * 0.002D);
                if (severity == 3) {
                    DustParticleOptions bloodMist = new DustParticleOptions(
                            new Vector3f(0.58F, 0.005F, 0.018F), 1.25F);
                    level.sendParticles(bloodMist, animal.getX(),
                            animal.getY() + animal.getBbHeight() * 0.42D, animal.getZ(),
                            5, animal.getBbWidth() * 0.28D, animal.getBbHeight() * 0.18D,
                            animal.getBbWidth() * 0.28D, 0.012D);
                }
            }
            if (level.getGameTime() % (severity == 3 ? 20L : 40L) == 0L) {
                // Short drifting trails around the face represent the parasite probing outward.
                double faceY = animal.getY() + animal.getBbHeight() * 0.82D;
                double side = animal.getBbWidth() * 0.32D;
                int tendrils = severity + 1;
                level.sendParticles(ParticleTypes.WITCH, animal.getX() - side, faceY,
                        animal.getZ(), tendrils, 0.07D, 0.10D, 0.07D, 0.012D);
                level.sendParticles(ParticleTypes.WITCH, animal.getX() + side, faceY,
                        animal.getZ(), tendrils, 0.07D, 0.10D, 0.07D, 0.012D);
                level.sendParticles(ParticleTypes.CRIMSON_SPORE, animal.getX(), faceY,
                        animal.getZ(), 3 + severity, 0.12D, 0.10D, 0.12D, 0.01D);
                if (severity == 3) {
                    level.playSound(null, animal.blockPosition(), SoundEvents.SLIME_SQUISH,
                            SoundSource.HOSTILE, 0.25F, 0.45F + level.random.nextFloat() * 0.2F);
                }
            }

            if (level.getGameTime() < hatchAt) continue;
            animal.getPersistentData().remove(INFECTED);
            animal.getPersistentData().remove(HATCH_AT);
            DustParticleOptions blood = new DustParticleOptions(new Vector3f(0.62F, 0.005F, 0.018F), 1.8F);
            level.sendParticles(blood, animal.getX(), animal.getY() + animal.getBbHeight() * 0.45D,
                    animal.getZ(), 48, 0.5D, 0.35D, 0.5D, 0.06D);
            level.sendParticles(ParticleTypes.CRIMSON_SPORE, animal.getX(), animal.getY() + 0.4D,
                    animal.getZ(), 32, 0.45D, 0.35D, 0.45D, 0.025D);
            level.playSound(null, animal.blockPosition(), SoundEvents.ZOMBIE_INFECT,
                    SoundSource.HOSTILE, 1.0F, 0.55F);

            double x = animal.getX(), y = animal.getY() + 0.12D, z = animal.getZ();
            float yaw = animal.getYRot();
            animal.hurt(level.damageSources().generic(), animal.getHealth() + 1.0F);
            ParasiteEntity larva = ModEntities.PARASITE.get().create(level);
            if (larva != null) {
                larva.setAgeDays(1);
                larva.moveTo(x, y, z, yaw, 0.0F);
                level.addFreshEntity(larva);
            }
        }
    }

    private static OfferingItem.Kind offeringKind(ItemStack stack) {
        if (stack.is(Items.COOKIE) || stack.is(ModItems.COOKIE_OFFERING.get())) return OfferingItem.Kind.COOKIE;
        if (stack.is(Items.SUGAR) || stack.is(ModItems.SUGAR_OFFERING.get())) return OfferingItem.Kind.SUGAR;
        if (stack.is(Items.CAKE) || stack.is(ModItems.CAKE_OFFERING.get())) return OfferingItem.Kind.CAKE;
        return null;
    }

    @SubscribeEvent public static void preyConsumed(LivingDropsEvent event) {
        if (!(event.getSource().getEntity() instanceof ParasiteEntity parasite)
                || event.getEntity() instanceof Player) return;

        // Most victims are devoured; occasionally the parasite only kills and leaves drops behind.
        if (parasite.getRandom().nextFloat() < 0.75F) {
            event.getDrops().clear();
            parasite.onPreyKilled(event.getEntity());
            event.getEntity().level().playSound(null, event.getEntity().blockPosition(),
                    SoundEvents.GENERIC_EAT, SoundSource.HOSTILE, 0.9F, 0.65F);
        }
    }

    @SubscribeEvent public static void parasiteRivalry(LivingHurtEvent event) {
        if (!(event.getEntity() instanceof ParasiteEntity victim)
                || !(event.getSource().getEntity() instanceof ParasiteEntity attacker)
                || victim == attacker || victim.level() != attacker.level()) return;
        victim.setTarget(attacker);
    }
}
