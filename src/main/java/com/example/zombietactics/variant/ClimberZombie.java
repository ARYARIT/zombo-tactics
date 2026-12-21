package com.example.zombietactics.variant;

import com.example.zombietactics.ZombieTactics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.navigation.WallClimberNavigation;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public class ClimberZombie extends GearedZombie {
    private static final EntityDataAccessor<Integer> STATE =
            SynchedEntityData.defineId(ClimberZombie.class, EntityDataSerializers.INT);

    private int detach;
    private int climbHold;
    private int slipTimer;
    private boolean wallContact;
    private boolean leaping;
    private ClimbSurface surface = ClimbSurface.STONE;

    public ClimberZombie(EntityType<? extends ClimberZombie> type, Level level) {
        super(type, level);
        addTag(ZombieTactics.TAG);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(STATE, 0);
    }

    @Override
    protected void addBehaviourGoals() {
        this.goalSelector.addGoal(2, new ClimberGoal(this));
        this.goalSelector.addGoal(7, new WaterAvoidingRandomStrollGoal(this, 1.0D));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        return new WallClimberNavigation(this, level);
    }

    @Override
    protected boolean convertsInWater() {
        return false;
    }

    public int getClimbState() {
        return this.entityData.get(STATE);
    }

    private void setClimbState(int state) {
        if (state != getClimbState()) {
            this.entityData.set(STATE, state);
        }
    }

    public ClimbSurface getSurface() {
        return surface;
    }

    public boolean isDetached() {
        return detach > 0;
    }

    public boolean isLeaping() {
        return leaping;
    }

    void setLeaping(boolean value) {
        leaping = value;
        if (value) {
            wallContact = false;
        }
    }

    @Override
    public boolean onClimbable() {
        return wallContact;
    }

    private BlockState wallState() {
        double hw = getBbWidth() * 0.5D + 0.12D;
        double[][] dirs = {{hw, 0.0D}, {-hw, 0.0D}, {0.0D, hw}, {0.0D, -hw}};
        for (double h : new double[] {0.6D, 1.4D}) {
            for (double[] d : dirs) {
                BlockPos p = BlockPos.containing(getX() + d[0], getY() + h, getZ() + d[1]);
                BlockState s = level().getBlockState(p);
                if (!s.getCollisionShape(level(), p).isEmpty() || s.is(BlockTags.CLIMBABLE)) {
                    return s;
                }
            }
        }
        return null;
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            return;
        }
        ModEntities.dawnCheck(this);
        if (detach > 0) {
            detach--;
            if (onGround()) {
                detach = Math.min(detach, 8);
            }
        }
        wallContact = detach <= 0 && !leaping && horizontalCollision;
        if (wallContact) {
            climbHold = 6;
            BlockState wall = wallState();
            if (wall != null) {
                surface = ClimbSurface.of(wall);
            }
            Vec3 m = getDeltaMovement();
            if (m.y > 0.0D) {
                setDeltaMovement(m.x, m.y * surface.speed, m.z);
            }
            if (++slipTimer >= 5) {
                slipTimer = 0;
                if (surface.slip > 0.0D && !onGround() && getRandom().nextDouble() < surface.slip) {
                    fallOff();
                }
            }
        } else {
            slipTimer = 0;
            if (climbHold > 0) {
                climbHold--;
            }
        }
        if (detach > 0) {
            setClimbState(onGround() ? 0 : 2);
        } else {
            setClimbState(climbHold > 0 ? 1 : 0);
        }
    }

    private void fallOff() {
        detach = 50;
        wallContact = false;
        climbHold = 0;
        setClimbState(2);
        setDeltaMovement(getDeltaMovement().multiply(0.3D, 0.0D, 0.3D).add(0.0D, -0.15D, 0.0D));
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean climbing = !level().isClientSide && (leaping || getClimbState() == 1) && !onGround();
        boolean result = super.hurt(source, amount);
        if (result && climbing && isAlive()) {
            detach = 60;
            leaping = false;
            wallContact = false;
            climbHold = 0;
            setClimbState(2);
            setDeltaMovement(getDeltaMovement().multiply(0.3D, 0.0D, 0.3D).add(0.0D, -0.15D, 0.0D));
        }
        return result;
    }
}
