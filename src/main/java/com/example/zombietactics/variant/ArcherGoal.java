package com.example.zombietactics.variant;

import com.example.zombietactics.Danger;
import com.example.zombietactics.Ground;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public class ArcherGoal extends Goal {
    private static final double MAX_RANGE = 26.0D;
    private static final double MELEE_ENTER = 2.7D;
    private static final double MELEE_EXIT = 4.2D;
    private static final double BACKOFF_DIST = 9.0D;
    private static final double NO_SHOT_BELOW = 4.5D;
    private static final int LOST_SIGHT_TICKS = 12;
    private static final int BLOCKED_PATIENCE = 30;

    private record Candidate(BlockPos pos, double score) {}

    private final ArcherZombie mob;
    private final NoAmmoBehavior noAmmo = new NoAmmoBehavior();
    private boolean melee;
    private int shotCooldown = 20;
    private int meleeCooldown;
    private int sightIn;
    private boolean los;
    private boolean lineBlocked;
    private int lostSightTicks;
    private int blockedTicks;
    private int repickIn;
    private BlockPos spot;
    private int moveRepath;

    public ArcherGoal(ArcherZombie mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        LivingEntity t = mob.getTarget();
        return t != null && t.isAlive();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        spot = null;
        melee = false;
        shotCooldown = 20;
        sightIn = 0;
        lostSightTicks = 0;
        blockedTicks = 0;
        repickIn = 0;
        noAmmo.reset();
    }

    @Override
    public void stop() {
        mob.stopUsingItem();
        mob.setAggressive(false);
        mob.getNavigation().stop();
        spot = null;
    }

    @Override
    public void tick() {
        LivingEntity t = mob.getTarget();
        if (t == null) {
            return;
        }
        mob.getLookControl().setLookAt(t, 40.0F, 40.0F);
        if (shotCooldown > 0) {
            shotCooldown--;
        }
        if (meleeCooldown > 0) {
            meleeCooldown--;
        }
        if (--sightIn <= 0) {
            sightIn = 4;
            updateSight(t);
        }
        double dist = mob.distanceTo(t);
        if (melee) {
            if (dist > MELEE_EXIT) {
                melee = false;
            }
        } else if (dist < MELEE_ENTER) {
            melee = true;
        }
        if (!mob.canShootAtAll()) {
            tickNoAmmo(t, dist);
        } else if (melee) {
            noAmmo.reset();
            tickMelee(t, dist);
        } else {
            noAmmo.reset();
            tickRanged(t, dist);
        }
    }

    private void tickNoAmmo(LivingEntity t, double dist) {
        mob.stopUsingItem();
        mob.setAggressive(false);
        if (mob.hasMeleeWeapon()) {
            noAmmo.reset();
            tickMelee(t, dist);
        } else {
            noAmmo.tick(mob, t);
        }
    }

    private void updateSight(LivingEntity t) {
        Level level = mob.level();
        Vec3 from = mob.getEyePosition();
        Vec3 chest = new Vec3(t.getX(), t.getY(0.6D), t.getZ());
        boolean clear = TacticsUtil.clear(level, from, t.getEyePosition(), mob) || TacticsUtil.clear(level, from, chest, mob);
        los = clear;
        lineBlocked = clear && TacticsUtil.allyInLine(mob, t, from, chest);
        lostSightTicks = clear ? 0 : lostSightTicks + 4;
        blockedTicks = lineBlocked ? blockedTicks + 4 : 0;
    }

    private void tickMelee(LivingEntity t, double dist) {
        mob.stopUsingItem();
        mob.setAggressive(false);
        mob.preferWeapon(true);
        if (TacticsUtil.inMeleeRange(mob, t)) {
            mob.getNavigation().stop();
            if (meleeCooldown <= 0) {
                meleeCooldown = 20;
                mob.swing(InteractionHand.MAIN_HAND);
                mob.doHurtTarget(t);
            }
        } else if (--moveRepath <= 0) {
            moveRepath = 6;
            mob.getNavigation().moveTo(t, 1.0D);
        }
    }

    private void tickRanged(LivingEntity t, double dist) {
        mob.setAggressive(true);
        mob.preferWeapon(false);
        if (!mob.hasBow()) {
            return;
        }
        boolean backing = false;
        if (dist < BACKOFF_DIST) {
            backing = backAway(t);
        }
        boolean sightLost = lostSightTicks >= LOST_SIGHT_TICKS;
        boolean blockedLong = blockedTicks >= BLOCKED_PATIENCE;
        boolean tooFar = dist > MAX_RANGE;
        boolean problem = sightLost || blockedLong || tooFar;
        repickIn--;
        if (!backing && (spot == null && repickIn <= 0 || problem && repickIn <= 0)) {
            pickSpot(t);
            repickIn = problem ? 25 : 60;
            if (blockedLong) {
                blockedTicks = 0;
            }
            if (spot == null && sightLost) {
                mob.getNavigation().moveTo(t, 1.0D);
            }
        }
        boolean moving = false;
        if (!backing && spot != null) {
            double d2 = mob.distanceToSqr(spot.getX() + 0.5D, spot.getY(), spot.getZ() + 0.5D);
            if (d2 > 2.25D) {
                moving = true;
                if (--moveRepath <= 0 || mob.getNavigation().isDone()) {
                    moveRepath = 10;
                    mob.getNavigation().moveTo(spot.getX() + 0.5D, spot.getY(), spot.getZ() + 0.5D, 1.0D);
                }
            } else {
                mob.getNavigation().stop();
            }
        }
        if (backing) {
            moving = true;
        }
        boolean canShoot = los && !lineBlocked && dist <= MAX_RANGE && dist >= NO_SHOT_BELOW && !sightLostNow();
        if (los && dist <= MAX_RANGE && dist >= NO_SHOT_BELOW && shotCooldown <= 10) {
            Vec3 eye = mob.getEyePosition();
            Vec3 way = new Vec3(t.getX(), t.getY(0.6D), t.getZ()).subtract(eye);
            Danger.corridor(mob, eye, eye.add(way.scale(Math.max(0.0D, 1.0D - 2.5D / way.length()))), 1.3D, 8);
        }
        handleBow(t, canShoot && !(moving && !backing));
    }

    private boolean sightLostNow() {
        return lostSightTicks >= LOST_SIGHT_TICKS;
    }

    private boolean backAway(LivingEntity t) {
        double ax = mob.getX() - t.getX();
        double az = mob.getZ() - t.getZ();
        double len = Math.sqrt(ax * ax + az * az);
        if (len < 1.0E-3D) {
            return false;
        }
        ax /= len;
        az /= len;
        if (!TacticsUtil.walkable(mob.level(), mob, ax, az, 1.4D)) {
            return false;
        }
        mob.getNavigation().stop();
        TacticsUtil.faceSmooth(mob, t.position(), 40.0F);
        mob.getMoveControl().strafe(-1.3F, 0.0F);
        return true;
    }

    private void handleBow(LivingEntity t, boolean canShoot) {
        if (!canShoot) {
            if (mob.isUsingItem()) {
                mob.stopUsingItem();
            }
            return;
        }
        if (mob.isUsingItem()) {
            int ticks = mob.getTicksUsingItem();
            if (ticks >= 20) {
                mob.stopUsingItem();
                if (los && !TacticsUtil.allyInLine(mob, t, mob.getEyePosition(), new Vec3(t.getX(), t.getY(0.6D), t.getZ()))) {
                    mob.performRangedAttack(t, BowItem.getPowerForTime(ticks));
                    shotCooldown = mob.level().getDifficulty() == Difficulty.HARD ? 12 : 20;
                    shotCooldown += mob.getRandom().nextInt(10);
                } else {
                    shotCooldown = 10;
                }
            }
        } else if (shotCooldown <= 0) {
            mob.startUsingItem(InteractionHand.MAIN_HAND);
        }
    }

    private void pickSpot(LivingEntity t) {
        Level level = mob.level();
        List<Monster> allies = level.getEntitiesOfClass(Monster.class, mob.getBoundingBox().inflate(32.0D),
                e -> e != mob && e != t && e.isAlive());
        RandomSource r = mob.getRandom();
        List<Candidate> list = new ArrayList<>();
        for (int i = 0; i < 18; i++) {
            double ang = r.nextDouble() * Math.PI * 2.0D;
            double rad = 3.0D + r.nextDouble() * 10.0D;
            int x = Mth.floor(mob.getX() + Math.cos(ang) * rad);
            int z = Mth.floor(mob.getZ() + Math.sin(ang) * rad);
            BlockPos g = Ground.groundAt(level, x, z, mob.getBlockY());
            if (g != null) {
                list.add(new Candidate(g, score(level, g, t, allies)));
            }
        }
        BlockPos here = mob.blockPosition();
        list.add(new Candidate(here, score(level, here, t, allies) + 1.5D));
        list.sort(Comparator.comparingDouble((Candidate c) -> -c.score()));
        spot = null;
        for (int i = 0; i < Math.min(3, list.size()); i++) {
            BlockPos p = list.get(i).pos();
            if (p.equals(here) || TacticsUtil.reachable(mob, p)) {
                spot = p;
                break;
            }
        }
    }

    private double score(Level level, BlockPos g, LivingEntity t, List<Monster> allies) {
        Vec3 eye = new Vec3(g.getX() + 0.5D, g.getY() + 1.62D, g.getZ() + 0.5D);
        Vec3 chest = new Vec3(t.getX(), t.getY(0.6D), t.getZ());
        double d = Math.sqrt(eye.distanceToSqr(t.getX(), t.getY(), t.getZ()));
        double s = 0.0D;
        if (d < 10.0D) {
            s -= (10.0D - d) * 2.0D;
        } else if (d > MAX_RANGE - 3.0D) {
            s -= (d - (MAX_RANGE - 3.0D)) * 1.5D;
        } else {
            s -= Math.abs(d - 16.0D) * 0.12D;
        }
        s += Mth.clamp(g.getY() - t.getY(), -3.0D, 6.0D) * 1.1D;
        if (!TacticsUtil.clear(level, eye, t.getEyePosition(), mob) && !TacticsUtil.clear(level, eye, chest, mob)) {
            s -= 9.0D;
        } else if (TacticsUtil.allyInLine(allies, eye, chest)) {
            s -= 3.5D;
        }
        Vec3 tp = t.position();
        int behind = 0;
        for (Monster m : allies) {
            if (m.distanceTo(t) < d - 1.5D) {
                double lat = TacticsUtil.lateral(eye, tp, m.position());
                if (lat > 1.2D && lat < 5.0D) {
                    behind++;
                }
            }
        }
        s += Math.min(3, behind) * 0.8D;
        s -= 0.07D * Math.sqrt(mob.distanceToSqr(g.getX() + 0.5D, g.getY(), g.getZ() + 0.5D));
        return s;
    }
}
