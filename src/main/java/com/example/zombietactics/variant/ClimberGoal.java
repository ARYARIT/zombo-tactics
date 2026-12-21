package com.example.zombietactics.variant;

import com.example.zombietactics.Ground;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

public class ClimberGoal extends Goal {
    private final ClimberZombie mob;
    private int repath;
    private int attackCooldown;
    private BlockPos detour;
    private int detourTicks;
    private int detourCooldown;
    private final ClimberLeap leap;

    public ClimberGoal(ClimberZombie mob) {
        this.mob = mob;
        this.leap = new ClimberLeap(mob);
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
        mob.setAggressive(true);
        repath = 0;
        detour = null;
    }

    @Override
    public void stop() {
        mob.setAggressive(false);
        mob.getNavigation().stop();
        detour = null;
        leap.cancel();
    }

    @Override
    public void tick() {
        LivingEntity t = mob.getTarget();
        if (t == null) {
            return;
        }
        mob.getLookControl().setLookAt(t, 30.0F, 30.0F);
        if (attackCooldown > 0) {
            attackCooldown--;
        }
        if (detourCooldown > 0) {
            detourCooldown--;
        }
        if (mob.isDetached()) {
            leap.cancel();
            return;
        }
        if (leap.tick(t)) {
            return;
        }
        if (detour == null && detourCooldown <= 0 && mob.onGround() && mob.horizontalCollision
                && mob.getSurface().slippery()) {
            detour = findRoughWall(t);
            detourCooldown = 80;
            detourTicks = 0;
            repath = 0;
        }
        if (detour != null) {
            detourTicks++;
            double d2 = mob.distanceToSqr(detour.getX() + 0.5D, detour.getY(), detour.getZ() + 0.5D);
            if (d2 < 2.25D || detourTicks > 120) {
                detour = null;
                repath = 0;
            } else if (--repath <= 0) {
                repath = 10;
                mob.getNavigation().moveTo(detour.getX() + 0.5D, detour.getY(), detour.getZ() + 0.5D, 1.1D);
            }
        }
        if (detour == null && --repath <= 0) {
            repath = 8;
            mob.getNavigation().moveTo(t, 1.1D);
        }
        if (attackCooldown <= 0 && TacticsUtil.inMeleeRange(mob, t)) {
            attackCooldown = 20;
            mob.swing(InteractionHand.MAIN_HAND);
            mob.doHurtTarget(t);
        }
    }

    private BlockPos findRoughWall(LivingEntity t) {
        Level level = mob.level();
        double dx = t.getX() - mob.getX();
        double dz = t.getZ() - mob.getZ();
        double len = Math.sqrt(dx * dx + dz * dz);
        if (len < 1.0E-3D) {
            return null;
        }
        dx /= len;
        dz /= len;
        double tx = -dz;
        double tz = dx;
        BlockPos best = null;
        double bestD = Double.MAX_VALUE;
        for (int o : new int[] {4, -4, 7, -7, 10, -10}) {
            int x = Mth.floor(mob.getX() + tx * o);
            int z = Mth.floor(mob.getZ() + tz * o);
            BlockPos g = Ground.groundAt(level, x, z, mob.getBlockY());
            if (g == null || Math.abs(g.getY() - mob.getBlockY()) > 2) {
                continue;
            }
            int rough = 0;
            for (int h = 0; h < 3; h++) {
                BlockPos w = BlockPos.containing(g.getX() + 0.5D + dx, g.getY() + h + 0.5D, g.getZ() + 0.5D + dz);
                BlockState s = level.getBlockState(w);
                if (s.getCollisionShape(level, w).isEmpty() || ClimbSurface.of(s).slippery()) {
                    break;
                }
                rough++;
            }
            if (rough < 3) {
                continue;
            }
            double d = Math.abs(o);
            if (d < bestD && TacticsUtil.reachable(mob, g)) {
                best = g;
                bestD = d;
            }
        }
        return best;
    }
}
