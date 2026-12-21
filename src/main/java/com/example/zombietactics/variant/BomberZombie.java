package com.example.zombietactics.variant;

import com.example.zombietactics.ZombieTactics;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

public class BomberZombie extends GearedZombie {
    private static final int TNT_CAP = 8;

    private static final EntityDataAccessor<Boolean> ARMED =
            SynchedEntityData.defineId(BomberZombie.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> WINDUP =
            SynchedEntityData.defineId(BomberZombie.class, EntityDataSerializers.BOOLEAN);

    private long rearmTick = -1;
    private boolean interrupted;

    public BomberZombie(EntityType<? extends BomberZombie> type, Level level) {
        super(type, level);
        addTag(ZombieTactics.TAG);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ARMED, true);
        builder.define(WINDUP, false);
    }

    @Override
    protected void addBehaviourGoals() {
        this.goalSelector.addGoal(2, new BomberThrowGoal(this));
        this.goalSelector.addGoal(7, new WaterAvoidingRandomStrollGoal(this, 1.0D));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
    }

    @Override
    protected boolean convertsInWater() {
        return false;
    }

    @Override
    public void stockUp(RandomSource random) {
        addToPack(new ItemStack(Items.TNT, 2 + random.nextInt(3)));
    }

    @Override
    protected boolean isSupply(ItemStack stack) {
        return stack.is(Items.TNT);
    }

    @Override
    protected int supplyCap() {
        return TNT_CAP;
    }

    public boolean hasTnt() {
        return hasSupply();
    }

    public void consumeTnt() {
        takeSupply();
        if (!hasTnt()) {
            setArmed(false);
        }
    }

    public boolean isArmed() {
        return this.entityData.get(ARMED);
    }

    public void setArmed(boolean armed) {
        this.entityData.set(ARMED, armed);
    }

    public boolean isWindingUp() {
        return this.entityData.get(WINDUP);
    }

    public void setWindingUp(boolean on) {
        if (on != isWindingUp()) {
            this.entityData.set(WINDUP, on);
        }
    }

    public void rearmAfter(int ticks) {
        rearmTick = level().getGameTime() + ticks;
    }

    public boolean takeInterrupt() {
        boolean r = interrupted;
        interrupted = false;
        return r;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean result = super.hurt(source, amount);
        if (result && !level().isClientSide && isWindingUp()) {
            interrupted = true;
        }
        return result;
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            return;
        }
        if (isArmed() && !hasTnt()) {
            setArmed(false);
        }
        if (!isArmed() && hasTnt() && (rearmTick < 0 || level().getGameTime() >= rearmTick)) {
            rearmTick = -1;
            setArmed(true);
        }
        ModEntities.dawnCheck(this);
    }
}
