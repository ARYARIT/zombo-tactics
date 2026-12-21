package com.example.zombietactics;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.level.GameRules;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import java.util.UUID;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingConversionEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

@EventBusSubscriber(modid = ZombieTactics.MODID)
public class TacticalEvents {
    public static boolean isBlockedMob(EntityType<?> t) {
        return t == EntityType.CREEPER || t == EntityType.SKELETON || t == EntityType.STRAY || t == EntityType.BOGGED
                || t == EntityType.SPIDER || t == EntityType.CAVE_SPIDER;
    }

    public static boolean isTactical(net.minecraft.world.entity.Entity e) {
        return e instanceof Zombie && e.getTags().contains(ZombieTactics.TAG);
    }

    @SubscribeEvent
    public static void onFinalizeSpawn(FinalizeSpawnEvent event) {
        MobSpawnType spawnType = event.getSpawnType();
        if (isBlockedMob(event.getEntity().getType())) {
            if (spawnType == MobSpawnType.SPAWN_EGG || spawnType == MobSpawnType.COMMAND
                    || spawnType == MobSpawnType.DISPENSER) {
                event.getEntity().addTag(ZombieTactics.ALLOWED_TAG);
            }
            return;
        }
        if (!(event.getEntity() instanceof Zombie zombie)) {
            return;
        }
        if (spawnType != MobSpawnType.SPAWN_EGG && spawnType != MobSpawnType.COMMAND) {
            return;
        }
        EntityType<?> type = zombie.getType();
        if (type == EntityType.ZOMBIE || type == EntityType.HUSK || type == EntityType.DROWNED) {
            zombie.addTag(ZombieTactics.TAG);
            zombie.setPersistenceRequired();
        } else if (com.example.zombietactics.variant.ModEntities.isVariant(type)) {
            zombie.setPersistenceRequired();
        }
    }

    @SubscribeEvent
    public static void onConversion(LivingConversionEvent.Pre event) {
        if (Settings.drowning && isTactical(event.getEntity())
                && (event.getOutcome() == EntityType.DROWNED || event.getOutcome() == EntityType.ZOMBIE)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) {
            return;
        }
        if (Settings.blockVanillaMobs && isBlockedMob(event.getEntity().getType())
                && !event.getEntity().getTags().contains(ZombieTactics.ALLOWED_TAG)) {
            event.setCanceled(true);
            return;
        }
        if (!(event.getEntity() instanceof Zombie zombie)) {
            return;
        }
        if (isTactical(zombie)) {
            attach(zombie);
            if (event.getLevel() instanceof ServerLevel joinLevel) {
                SquadManager.of(joinLevel).track(zombie);
            }
            return;
        }
        EntityType<?> type = zombie.getType();
        boolean plainZombie = type == EntityType.ZOMBIE || type == EntityType.HUSK || type == EntityType.DROWNED;
        if (plainZombie && !event.loadedFromDisk() && !Settings.allowNatural) {
            event.setCanceled(true);
        }
    }

    static void attach(Zombie zombie) {
        zombie.targetSelector.removeAllGoals(g -> g instanceof NearestAttackableTargetGoal<?>);
        zombie.goalSelector.addGoal(-3, new com.example.zombietactics.learning.StunGoal(zombie));
        zombie.goalSelector.addGoal(-2, new com.example.zombietactics.learning.StackGoal(zombie));
        zombie.goalSelector.addGoal(-1, new SurvivalGoal(zombie));
        if (zombie.getType() != EntityType.DROWNED) {
            zombie.goalSelector.addGoal(3, new net.minecraft.world.entity.ai.goal.FloatGoal(zombie));
        }
        zombie.goalSelector.addGoal(-2, new DodgeGoal(zombie));
        zombie.goalSelector.addGoal(0, new TacticalGoal(zombie));
        zombie.goalSelector.addGoal(1, new SuspicionGoal(zombie));
        zombie.setCanPickUpLoot(false);
        zombie.goalSelector.addGoal(-1, new com.example.zombietactics.variant.ScavengeGoal(zombie));
        zombie.goalSelector.addGoal(8, new com.example.zombietactics.variant.PickupGoal(zombie));
        com.example.zombietactics.variant.ZombieGear.init(zombie);
    }

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (event.getLevel() instanceof ServerLevel level) {
            SquadManager.of(level).tick();
        }
    }

    @SubscribeEvent
    public static void onExplosion(ExplosionEvent.Detonate event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        Explosion explosion = event.getExplosion();
        Vec3 center = explosion.center();
        if (explosion.getDirectSourceEntity() instanceof PrimedTnt tnt
                && tnt.getTags().contains(ZombieTactics.BOMBER_TNT_TAG)
                && !level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)) {
            event.getAffectedBlocks().clear();
        }
        Acoustics.explosion(level, center);
        double radius = Math.min(SoundHearing.MAX_RADIUS, 40.0 + event.getAffectedBlocks().size() / 8.0);
        UUID source = explosion.getIndirectSourceEntity() instanceof Player p ? p.getUUID() : null;
        if (Settings.hearWorldSounds) {
            Noise.emit(level, center, radius, true, source);
        }
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        SquadManager.clearAll();
        com.example.zombietactics.learning.Stacking.clearAll();
        Perception.reset();
        Acoustics.reset();
        Noise.clear();
        NoiseSources.clear();
        CaveEcho.clear();
        com.example.zombietactics.learning.Evolution.reset();
        TacticStats.GLOBAL.reset();
        Danger.clear();
        com.example.zombietactics.variant.ZombieGear.clearIgnored();
    }

    @SubscribeEvent
    public static void onDamageDone(LivingDamageEvent.Post event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide()) {
            return;
        }
        DamageSource src = event.getSource();
        if (src.getEntity() instanceof Zombie attacker && isTactical(attacker) && src.getDirectEntity() == attacker
                && src.is(DamageTypes.MOB_ATTACK)) {
            com.example.zombietactics.variant.ZombieGear.wearWeapon(attacker);
        }
        if (victim instanceof Zombie z && isTactical(z)) {
            com.example.zombietactics.variant.ZombieGear.wearArmor(z, src, event.getNewDamage());
        }
    }
}
