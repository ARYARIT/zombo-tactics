package com.example.zombietactics.variant;

import com.example.zombietactics.Settings;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Zombie;

public class PickupGoal extends Goal {
    private final Zombie zombie;
    private int delay;

    public PickupGoal(Zombie zombie) {
        this.zombie = zombie;
    }

    @Override
    public boolean canUse() {
        return Settings.scavenge && zombie.isAlive();
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public void tick() {
        if (--delay > 0) {
            return;
        }
        delay = 4;
        for (ItemEntity e : zombie.level().getEntitiesOfClass(ItemEntity.class,
                zombie.getBoundingBox().inflate(1.0D, 0.5D, 1.0D), i -> i.isAlive() && !i.hasPickUpDelay())) {
            if (ZombieGear.absorb(zombie, e)) {
                return;
            }
        }
    }
}
