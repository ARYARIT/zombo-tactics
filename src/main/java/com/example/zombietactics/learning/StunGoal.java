package com.example.zombietactics.learning;

import com.example.zombietactics.SquadManager;
import com.example.zombietactics.ZombieAgent;
import java.util.EnumSet;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.phys.Vec3;

public class StunGoal extends Goal {
    private final Zombie zombie;

    public StunGoal(Zombie zombie) {
        this.zombie = zombie;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
    }

    private boolean stunned() {
        ZombieAgent a = SquadManager.agentOf(zombie);
        return a != null && a.stunUntil > zombie.level().getGameTime();
    }

    @Override
    public boolean canUse() {
        return stunned();
    }

    @Override
    public boolean canContinueToUse() {
        return stunned();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        zombie.getNavigation().stop();
    }

    @Override
    public void tick() {
        zombie.getNavigation().stop();
        Vec3 m = zombie.getDeltaMovement();
        zombie.setDeltaMovement(m.x * 0.3, m.y, m.z * 0.3);
        zombie.setAggressive(false);
        double ang = zombie.tickCount * 0.5;
        zombie.getLookControl().setLookAt(zombie.getX() + Math.cos(ang) * 3.0, zombie.getEyeY() - 1.0,
                zombie.getZ() + Math.sin(ang) * 3.0, 40.0F, 40.0F);
        if (zombie.tickCount % 10 == 0 && zombie.level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.CRIT, zombie.getX(), zombie.getEyeY() + 0.3, zombie.getZ(), 3, 0.25, 0.05,
                    0.25, 0.02);
        }
    }
}
