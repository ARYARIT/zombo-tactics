package com.example.zombietactics;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.phys.Vec3;

public class DodgeGoal extends Goal {
    private final Zombie zombie;
    private Vec3 to;
    private int repath;

    public DodgeGoal(Zombie zombie) {
        this.zombie = zombie;
        setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        if (!Settings.dodge || !zombie.onGround() || zombie instanceof com.example.zombietactics.variant.SuicideZombie s && s.isFusing()) {
            return false;
        }
        to = Danger.escape(zombie);
        return to != null;
    }

    @Override
    public void start() {
        repath = 0;
        move();
    }

    @Override
    public void tick() {
        move();
    }

    private void move() {
        if (to == null || --repath > 0) {
            return;
        }
        repath = 3;
        BlockPos g = Ground.groundAt(zombie.level(), Mth.floor(to.x), Mth.floor(to.z), zombie.getBlockY());
        if (g != null) {
            zombie.getNavigation().moveTo(g.getX() + 0.5, g.getY(), g.getZ() + 0.5, 1.3);
        } else {
            zombie.getMoveControl().setWantedPosition(zombie.getX(), zombie.getY(), zombie.getZ(), 1.0);
        }
    }

    @Override
    public void stop() {
        zombie.getNavigation().stop();
    }
}
