package com.example.zombietactics.variant;

import com.example.zombietactics.Ground;
import com.example.zombietactics.Settings;
import com.example.zombietactics.learning.Evolution;
import com.example.zombietactics.learning.HordeMind;
import com.example.zombietactics.learning.Profile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class ClimberLeap {
    private final ClimberZombie mob;
    private Vec3 from;
    private Vec3 to;
    private Vec3 wall;
    private double arc;
    private int ticks;
    private int duration;
    private int cling;
    private int cooldown = 20;

    ClimberLeap(ClimberZombie mob) {
        this.mob = mob;
    }

    boolean tick(LivingEntity target) {
        if (cooldown > 0) {
            cooldown--;
        }
        if (to != null) {
            fly();
            return true;
        }
        if (cling > 0) {
            cling--;
            Vec3 m = mob.getDeltaMovement();
            mob.setDeltaMovement(wall.x * 0.15D, m.y, wall.z * 0.15D);
            return true;
        }
        if (!Settings.climberLeaps || cooldown > 0 || mob.tickCount % 5 != 0 || !(mob.level() instanceof ServerLevel level)) {
            return false;
        }
        boolean climbing = mob.getClimbState() == 1 && !mob.onGround();
        if (!climbing && !(mob.onGround() && needsLeap(target))) {
            return false;
        }
        return plan(level, target, climbing);
    }

    void cancel() {
        to = null;
        cling = 0;
        mob.setLeaping(false);
    }

    private boolean needsLeap(LivingEntity t) {
        Path path = mob.getNavigation().getPath();
        if (path != null && !path.canReach()) {
            return true;
        }
        Vec3 dir = t.position().subtract(mob.position()).multiply(1.0D, 0.0D, 1.0D);
        if (dir.lengthSqr() < 9.0D) {
            return false;
        }
        dir = dir.normalize();
        BlockPos g = Ground.groundAt(mob.level(), (int) Math.floor(mob.getX() + dir.x * 1.3D),
                (int) Math.floor(mob.getZ() + dir.z * 1.3D), mob.getBlockY());
        return g == null || g.getY() < mob.getBlockY() - 2;
    }

    private boolean plan(ServerLevel level, LivingEntity t, boolean climbing) {
        Profile p = Settings.learning && t instanceof ServerPlayer sp ? HordeMind.profile(level, sp) : null;
        double iq = Evolution.iq(Evolution.day(level), p);
        double range = Settings.leapMin + Math.max(0.0D, Settings.leapMax - Settings.leapMin) * iq;
        Vec3 start = mob.position();
        double base = Math.atan2(t.getZ() - start.z, t.getX() - start.x);
        double bestDist = start.distanceTo(t.position()) - 1.5D;
        Vec3 best = null;
        Vec3 bestWall = null;
        double bestArc = 0.0D;
        for (double off : new double[] {0.0D, 0.4D, -0.4D, 0.9D, -0.9D, 1.4D, -1.4D}) {
            double ux = Math.cos(base + off);
            double uz = Math.sin(base + off);
            Direction face = Direction.getNearest(ux, 0.0D, uz);
            for (double d = range; d >= 2.0D; d -= 1.0D) {
                int x = (int) Math.floor(start.x + ux * d);
                int z = (int) Math.floor(start.z + uz * d);
                for (int dy = 1; dy >= -3; dy--) {
                    BlockPos cell = new BlockPos(x, mob.getBlockY() + dy, z);
                    if (!level.hasChunkAt(cell)) {
                        continue;
                    }
                    Vec3 end = Vec3.atBottomCenterOf(cell);
                    Vec3 grip = null;
                    if (grippable(level, cell.relative(face)) && grippable(level, cell.relative(face).above())) {
                        grip = new Vec3(face.getStepX(), 0.0D, face.getStepZ());
                        end = end.add(grip.scale(0.18D));
                    } else if (!cell.equals(Ground.groundAt(level, x, z, cell.getY() - 6))) {
                        continue;
                    }
                    double left = end.distanceTo(t.position());
                    double h = 0.6D + d * 0.12D;
                    if (left < bestDist && clearArc(start, end, h)) {
                        bestDist = left;
                        best = end;
                        bestWall = grip;
                        bestArc = h;
                    }
                }
            }
        }
        if (best == null) {
            cooldown = 20;
            return false;
        }
        from = start;
        to = best;
        wall = bestWall;
        arc = bestArc;
        ticks = 0;
        duration = Math.max(8, (int) Math.ceil(start.distanceTo(best) / 0.4D));
        cooldown = 80 - (int) (50 * iq);
        mob.setLeaping(true);
        mob.getNavigation().stop();
        mob.playSound(SoundEvents.GOAT_LONG_JUMP, 0.8F, 0.8F);
        return true;
    }

    private static boolean grippable(ServerLevel level, BlockPos p) {
        BlockState s = level.getBlockState(p);
        return !s.getCollisionShape(level, p).isEmpty() && s.getFluidState().isEmpty()
                && !ClimbSurface.of(s).slippery();
    }

    private Vec3 point(Vec3 a, Vec3 b, double h, double s) {
        return a.lerp(b, s).add(0.0D, h * 4.0D * s * (1.0D - s), 0.0D);
    }

    private boolean clearArc(Vec3 a, Vec3 b, double h) {
        int n = (int) Math.ceil(a.distanceTo(b) * 3.0D);
        for (int i = 1; i <= n; i++) {
            Vec3 q = point(a, b, h, i / (double) n);
            AABB box = mob.getDimensions(mob.getPose()).makeBoundingBox(q).deflate(0.02D);
            if (!mob.level().noCollision(mob, box) || mob.level().containsAnyLiquid(box)) {
                return false;
            }
        }
        return true;
    }

    private void fly() {
        if (!mob.isLeaping() || mob.isDetached() || ticks > 2 && mob.horizontalCollision && ticks < duration - 3) {
            cancel();
            return;
        }
        ticks++;
        Vec3 next = point(from, to, arc, Math.min(1.0D, ticks / (double) duration));
        mob.setDeltaMovement(next.subtract(mob.position()));
        mob.fallDistance = 0.0F;
        mob.setYRot((float) (Math.atan2(to.z - from.z, to.x - from.x) * 180.0D / Math.PI) - 90.0F);
        if (ticks >= duration) {
            to = null;
            cling = wall != null ? 12 : 0;
            mob.setLeaping(false);
        }
    }
}
