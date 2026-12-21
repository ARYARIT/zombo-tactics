package com.example.zombietactics.learning;

import com.example.zombietactics.Settings;
import com.example.zombietactics.Squad;
import com.example.zombietactics.SquadManager;
import com.example.zombietactics.TacticalEvents;
import com.example.zombietactics.ZombieAgent;
import com.example.zombietactics.ZombieTactics;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.monster.Zombie;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.level.BlockEvent;

@EventBusSubscriber(modid = ZombieTactics.MODID)
public final class LearningEvents {
    private LearningEvents() {}

    @SubscribeEvent
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (!Settings.learning || !(event.getEntity() instanceof ServerPlayer sp) || !(sp.level() instanceof ServerLevel level)) {
            return;
        }
        Profile.mark(HordeMind.profile(level, sp).placed, event.getPos());
    }

    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (!Settings.learning || !(event.getPlayer() instanceof ServerPlayer sp) || !(sp.level() instanceof ServerLevel level)) {
            return;
        }
        Profile.mark(HordeMind.profile(level, sp).dug, event.getPos());
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof Zombie z) || !TacticalEvents.isTactical(z) || !(z.level() instanceof ServerLevel level)) {
            return;
        }
        com.example.zombietactics.SurvivalGoal.dropShears(z);
        ZombieAgent a = SquadManager.agentOf(z);
        if (a == null) {
            return;
        }
        DamageSource src = event.getSource();
        Squad s = a.squad;
        boolean pyramidFall = level.getGameTime() < a.pyramidFallUntil && Learning.kindOf(src) == Learning.DeathKind.FALL;
        if (s != null && !pyramidFall) {
            s.onMemberDeath(src);
        }
        if (a.stackJob != null) {
            Stacking.of(level).onHit(a, true, src.is(DamageTypeTags.IS_PROJECTILE), 20.0F);
        }
    }

    @SubscribeEvent
    public static void onHurt(LivingDamageEvent.Post event) {
        if (!(event.getEntity() instanceof Zombie z) || !TacticalEvents.isTactical(z) || z.isDeadOrDying()
                || !(z.level() instanceof ServerLevel level)) {
            return;
        }
        DamageSource src = event.getSource();
        boolean projectile = src.is(DamageTypeTags.IS_PROJECTILE);
        if (Settings.learning && projectile && src.getEntity() instanceof ServerPlayer sp) {
            double dist = sp.distanceTo(z);
            if (dist >= 5.0 && Learning.covered(level, sp)) {
                HordeMind.gain(level, HordeMind.profile(level, sp), Skill.COVER_FIRE, Math.min(1.0, dist / 18.0),
                        "по ним стреляют из укрытия");
            }
        }
        ZombieAgent a = SquadManager.agentOf(z);
        if (a != null && a.stackJob != null) {
            Stacking.of(level).onHit(a, false, projectile, event.getNewDamage());
        }
    }
}
