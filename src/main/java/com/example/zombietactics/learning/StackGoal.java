package com.example.zombietactics.learning;

import com.example.zombietactics.SquadManager;
import com.example.zombietactics.ZombieAgent;
import com.example.zombietactics.ZombieAgent.StackRole;
import com.example.zombietactics.variant.TacticsUtil;
import java.util.EnumSet;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.phys.Vec3;

public class StackGoal extends Goal {
    private final Zombie zombie;
    private int repath;
    private int attackCooldown;

    public StackGoal(Zombie zombie) {
        this.zombie = zombie;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
    }

    private ZombieAgent agent() {
        return SquadManager.agentOf(zombie);
    }

    @Override
    public boolean canUse() {
        ZombieAgent a = agent();
        return a != null && a.stackJob != null && a.stackRole != StackRole.NONE;
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public void start() {
        repath = 0;
    }

    @Override
    public void stop() {
        zombie.getNavigation().stop();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        ZombieAgent a = agent();
        if (a == null || a.stackJob == null) {
            return;
        }
        Stacking.Job j = a.stackJob;
        if (attackCooldown > 0) {
            attackCooldown--;
        }
        if (a.perched) {
            zombie.getNavigation().stop();
            Vec3 m = zombie.getDeltaMovement();
            zombie.setDeltaMovement(0.0, m.y, 0.0);
            zombie.getLookControl().setLookAt(j.dest.getX() + 0.5, zombie.getEyeY(), j.dest.getZ() + 0.5, 30.0F, 30.0F);
            LivingEntity t = zombie.getTarget();
            if (a.stackRole == StackRole.CLIMBER && t != null && t.isAlive() && attackCooldown <= 0
                    && TacticsUtil.inMeleeRange(zombie, t)) {
                attackCooldown = 20;
                zombie.swing(InteractionHand.MAIN_HAND);
                zombie.doHurtTarget(t);
            }
            return;
        }
        if (a.stackCell != null && --repath <= 0) {
            repath = 6;
            if (zombie.distanceToSqr(a.stackCell) > 0.4) {
                zombie.getNavigation().moveTo(a.stackCell.x, a.stackCell.y, a.stackCell.z, 1.15);
            }
        }
        zombie.getLookControl().setLookAt(j.dest.getX() + 0.5, zombie.getEyeY(), j.dest.getZ() + 0.5, 20.0F, 20.0F);
    }
}
