package com.example.zombietactics.variant;

import com.example.zombietactics.Settings;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.phys.Vec3;

final class NoAmmoBehavior {
    private boolean decided;
    private boolean retreat;
    private int retreatTicks;
    private int repath;
    private int attackCooldown;

    void reset() {
        decided = false;
        retreat = false;
        retreatTicks = 0;
    }

    void tick(Zombie mob, LivingEntity t) {
        if (!decided) {
            decided = true;
            retreat = !ZombieGear.hasRealWeapon(mob) && mob.getRandom().nextDouble() < Settings.retreatChance;
            retreatTicks = 160 + mob.getRandom().nextInt(120);
        }
        if (attackCooldown > 0) {
            attackCooldown--;
        }
        mob.stopUsingItem();
        mob.setAggressive(false);
        mob.getLookControl().setLookAt(t, 30.0F, 30.0F);
        boolean inRange = TacticsUtil.inMeleeRange(mob, t);

        if (retreat) {
            if (--retreatTicks <= 0) {
                retreat = false;
            } else {
                if (inRange) {
                    hit(mob, t);
                } else if (--repath <= 0) {
                    repath = 10;
                    ItemEntity item = ZombieGear.findWanted(mob, 20.0D);
                    if (item != null && item.distanceTo(t) > 4.0D) {
                        mob.getNavigation().moveTo(item, 1.1D);
                    } else if (mob.distanceTo(t) < 22.0D) {
                        Vec3 away = DefaultRandomPos.getPosAway(mob, 14, 6, t.position());
                        if (away != null) {
                            mob.getNavigation().moveTo(away.x, away.y, away.z, 1.15D);
                        }
                    } else {
                        mob.getNavigation().stop();
                    }
                }
                return;
            }
        }
        if (inRange) {
            mob.getNavigation().stop();
            hit(mob, t);
        } else if (--repath <= 0) {
            repath = 6;
            mob.getNavigation().moveTo(t, 1.0D);
        }
    }

    private void hit(Zombie mob, LivingEntity t) {
        if (attackCooldown <= 0) {
            attackCooldown = 20;
            mob.swing(InteractionHand.MAIN_HAND);
            mob.doHurtTarget(t);
        }
    }
}
