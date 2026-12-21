package com.example.zombietactics;

import com.example.zombietactics.ZombieAgent.Role;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.Zombie;

public class TacticalGoal extends Goal {
    private final Zombie zombie;
    private int repath;

    public TacticalGoal(Zombie zombie) {
        this.zombie = zombie;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    private ZombieAgent agent() {
        return SquadManager.agentOf(zombie);
    }

    @Override
    public boolean canUse() {
        ZombieAgent a = agent();
        if (a == null || a.squad == null || a.waypoint == null) {
            return false;
        }
        if (a.squad.phase == Squad.Phase.ASSAULT || a.recentlyHurt()) {
            return false;
        }
        return a.role != Role.IDLE;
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
    public void tick() {
        ZombieAgent a = agent();
        if (a == null || a.waypoint == null) {
            return;
        }
        BlockPos wp = a.waypoint;
        double dx = wp.getX() + 0.5 - zombie.getX();
        double dz = wp.getZ() + 0.5 - zombie.getZ();
        double dist2 = dx * dx + dz * dz;

        if (--repath <= 0) {
            repath = 8 + zombie.getRandom().nextInt(5);
            if (dist2 > 2.25) {
                double speed = a.role == Role.FLANKER ? 1.15 : a.role == Role.RETREAT ? 1.2 : 1.0;
                if (a.role == Role.SEARCH && a.squad != null && a.squad.recentContact(zombie.level().getGameTime())) {
                    speed = 1.25;
                }
                if (a.role == Role.PATROL) {
                    speed = 0.75;
                }
                if (a.alert == ZombieAgent.Alert.SUSPICIOUS) {
                    speed *= 0.85;
                }
                zombie.getNavigation().moveTo(wp.getX() + 0.5, wp.getY(), wp.getZ() + 0.5, speed);
            } else {
                zombie.getNavigation().stop();
            }
        }
        if (a.inPlace && a.squad != null && a.squad.target != null && a.role != Role.RETREAT && a.role != Role.SEARCH) {
            zombie.getLookControl().setLookAt(a.squad.target, 30.0F, 30.0F);
        }
        if (a.role == Role.SEARCH && a.lookAround && a.inPlace) {
            double ang = zombie.tickCount * 0.07 + zombie.getId();
            zombie.getLookControl().setLookAt(zombie.getX() + Math.cos(ang) * 6.0, zombie.getEyeY(),
                    zombie.getZ() + Math.sin(ang) * 6.0, 12.0F, 40.0F);
        }
    }
}
