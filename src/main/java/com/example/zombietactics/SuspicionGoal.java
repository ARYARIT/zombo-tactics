package com.example.zombietactics;

import java.util.EnumSet;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.phys.Vec3;

public class SuspicionGoal extends Goal {
    private final Zombie zombie;

    public SuspicionGoal(Zombie zombie) {
        this.zombie = zombie;
        setFlags(EnumSet.of(Flag.LOOK));
    }

    private ZombieAgent agent() {
        return SquadManager.agentOf(zombie);
    }

    @Override
    public boolean canUse() {
        ZombieAgent a = agent();
        return a != null && a.suspectPos != null && a.alert == ZombieAgent.Alert.SUSPICIOUS
                && zombie.level().getGameTime() - a.suspectTick < 60;
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public void tick() {
        ZombieAgent a = agent();
        if (a != null && a.suspectPos != null) {
            Vec3 p = a.suspectPos;
            zombie.getLookControl().setLookAt(p.x, p.y + 1.0, p.z, 25.0F, 30.0F);
        }
    }
}
