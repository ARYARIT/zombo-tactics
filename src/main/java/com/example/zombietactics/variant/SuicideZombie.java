package com.example.zombietactics.variant;

import com.example.zombietactics.ZombieTactics;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.Level;

public class SuicideZombie extends GearedZombie {
    private static final EntityDataAccessor<Integer> BLINK =
            SynchedEntityData.defineId(SuicideZombie.class, EntityDataSerializers.INT);
    private static final int FUSE_TICKS = 10;

    private int fuse = -1;
    private boolean exploded;

    public SuicideZombie(EntityType<? extends SuicideZombie> type, Level level) {
        super(type, level);
        addTag(ZombieTactics.TAG);
    }

    public static AttributeSupplier.Builder attributes() {
        return Zombie.createAttributes().add(Attributes.MOVEMENT_SPEED, 0.36D).add(Attributes.MAX_HEALTH, 14.0D);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(BLINK, 20);
    }

    @Override
    protected void addBehaviourGoals() {
        this.goalSelector.addGoal(2, new SuicideGoal(this));
        this.goalSelector.addGoal(7, new WaterAvoidingRandomStrollGoal(this, 1.0D));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
    }

    @Override
    protected boolean convertsInWater() {
        return false;
    }

    @Override
    public boolean usesWeapons() {
        return false;
    }

    public int getBlink() {
        return this.entityData.get(BLINK);
    }

    public boolean isFusing() {
        return fuse >= 0;
    }

    public void startFuse() {
        startFuse(FUSE_TICKS);
    }

    public void startFuse(int ticks) {
        if (fuse < 0) {
            fuse = ticks;
            playSound(SoundEvents.CREEPER_PRIMED, 1.0F, 0.5F);
        }
    }

    public void detonate(float power) {
        if (level().isClientSide || exploded) {
            return;
        }
        exploded = true;
        level().explode(this, getX(), getY(0.5D), getZ(), power, Level.ExplosionInteraction.MOB);
        for (net.minecraft.world.entity.EquipmentSlot slot : net.minecraft.world.entity.EquipmentSlot.values()) {
            if (getEquipmentDropChance(slot) > 1.0F && !getItemBySlot(slot).isEmpty()) {
                spawnAtLocation(getItemBySlot(slot));
            }
        }
        discard();
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            return;
        }
        if (fuse >= 0) {
            fuse--;
            if (fuse <= 0) {
                detonate((float) com.example.zombietactics.Settings.suicideBlast);
                return;
            }
        } else {
            ModEntities.dawnCheck(this);
        }
        if (tickCount % 4 == 0) {
            int period;
            if (fuse >= 0) {
                period = 2;
            } else {
                Player p = level().getNearestPlayer(this, 40.0D);
                period = p == null ? 20 : Mth.clamp((int) (2.0D + distanceTo(p) * 0.6D), 3, 20);
            }
            if (period != getBlink()) {
                this.entityData.set(BLINK, period);
            }
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!level().isClientSide && !exploded && isAlive() && amount >= 1.0F && isVestShot(source)) {
            detonate((float) com.example.zombietactics.Settings.suicideBlast);
            return true;
        }
        return super.hurt(source, amount);
    }

    private boolean isVestShot(DamageSource source) {
        Entity direct = source.getDirectEntity();
        if (direct instanceof Projectile proj) {
            Vec3 v = proj.getDeltaMovement();
            double h2 = v.x * v.x + v.z * v.z;
            double y = proj.getY();
            if (h2 > 1.0E-6D) {
                double t = ((getX() - proj.getX()) * v.x + (getZ() - proj.getZ()) * v.z) / h2;
                y += v.y * Mth.clamp(t, 0.0D, 1.5D);
            }
            return y >= getY() + 0.5D && y <= getY() + 1.65D;
        }
        if (source.is(DamageTypeTags.IS_PROJECTILE)) {
            return true;
        }
        Entity attacker = source.getEntity();
        return attacker != null && direct == attacker && attacker.distanceToSqr(this) > 7.0D * 7.0D;
    }

    @Override
    public void die(DamageSource source) {
        if (!level().isClientSide && !exploded) {
            exploded = true;
            level().explode(this, getX(), getY(0.5D), getZ(), 1.8F, Level.ExplosionInteraction.MOB);
        }
        super.die(source);
    }
}
