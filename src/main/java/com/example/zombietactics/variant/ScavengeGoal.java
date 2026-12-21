package com.example.zombietactics.variant;

import com.example.zombietactics.Settings;
import java.util.EnumSet;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Zombie;

public class ScavengeGoal extends Goal {
    private final Zombie zombie;
    private ItemEntity item;
    private int scanIn;
    private int repath;
    private int ticks;
    private int stalled;
    private double best;

    public ScavengeGoal(Zombie zombie) {
        this.zombie = zombie;
        setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        if (!Settings.scavenge || zombie.getTarget() != null) {
            return false;
        }
        if (--scanIn > 0) {
            return false;
        }
        scanIn = 20 + zombie.getId() % 10;
        double range = ZombieGear.needy(zombie) ? Settings.scavengeRange * 2.2D : Settings.scavengeRange;
        item = ZombieGear.findWanted(zombie, range);
        if (item != null && zombie.distanceToSqr(item) >= 2.25D && !TacticsUtil.reachable(zombie, item.blockPosition())) {
            ZombieGear.ignore(zombie, item);
            item = null;
        }
        return item != null;
    }

    @Override
    public boolean canContinueToUse() {
        return zombie.getTarget() == null && item != null && item.isAlive() && ticks < 240 && stalled < 60
                && ZombieGear.want(zombie, item.getItem()) > 0.0D;
    }

    @Override
    public void start() {
        ticks = 0;
        repath = 0;
        stalled = 0;
        best = Double.MAX_VALUE;
    }

    @Override
    public void stop() {
        zombie.getNavigation().stop();
        if (item != null && item.isAlive() && (stalled >= 60 || ticks >= 240)) {
            ZombieGear.ignore(zombie, item);
        }
        item = null;
    }

    @Override
    public void tick() {
        ticks++;
        if (item == null) {
            return;
        }
        double d = zombie.distanceTo(item);
        if (d < best - 0.5D) {
            best = d;
            stalled = 0;
        } else {
            stalled++;
        }
        if (zombie.distanceToSqr(item) < 2.25D && !item.hasPickUpDelay()) {
            ZombieGear.absorb(zombie, item);
            return;
        }
        if (--repath <= 0) {
            repath = 10;
            zombie.getNavigation().moveTo(item, 1.0D);
        }
    }
}
