package com.example.zombietactics.variant;

import com.example.zombietactics.ZombieTactics;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.Level;

public class TacticalZombie extends GearedZombie {
    public TacticalZombie(EntityType<? extends TacticalZombie> type, Level level) {
        super(type, level);
        addTag(ZombieTactics.TAG);
    }

    @Override
    protected boolean convertsInWater() {
        return false;
    }
}
