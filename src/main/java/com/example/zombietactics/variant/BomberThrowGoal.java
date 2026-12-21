package com.example.zombietactics.variant;

import com.example.zombietactics.Danger;
import com.example.zombietactics.Ground;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public class BomberThrowGoal extends Goal {
    private static final double G = 0.04D;
    private static final double D = 0.98D;
    private static final int WINDUP_TICKS = 16;
    private static final double MIN_IMPACT_DIST = 8.0D;
    private static final double ALLY_RADIUS = 4.5D;

    private record Throw(Vec3 start, Vec3 velocity, int fuse, Vec3 impact, Vec3 aim) {}

    private final BomberZombie mob;
    private final NoAmmoBehavior noAmmo = new NoAmmoBehavior();
    private int cooldown = 40;
    private int windup = -1;
    private Throw pending;
    private Planning planning;
    private int thinkIn;
    private int moveRepath;
    private int evadeTicks;
    private BlockPos evadeSpot;

    public BomberThrowGoal(BomberZombie mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        LivingEntity t = mob.getTarget();
        return t != null && t.isAlive();
    }

    @Override
    public boolean canContinueToUse() {
        return canUse() || windup >= 0 || evadeTicks > 0;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        mob.setAggressive(true);
        thinkIn = 0;
    }

    @Override
    public void stop() {
        windup = -1;
        pending = null;
        planning = null;
        evadeTicks = 0;
        mob.setWindingUp(false);
        mob.setAggressive(false);
        mob.getNavigation().stop();
    }

    @Override
    public void tick() {
        if (mob.takeInterrupt() && windup >= 0) {
            fumble();
            return;
        }
        LivingEntity t = mob.getTarget();
        if (windup >= 0) {
            tickWindup(t);
            return;
        }
        if (evadeTicks > 0) {
            tickEvade();
            return;
        }
        if (t == null) {
            planning = null;
            return;
        }
        if (!mob.hasTnt()) {
            planning = null;
            noAmmo.tick(mob, t);
            return;
        }
        noAmmo.reset();
        mob.getLookControl().setLookAt(t, 30.0F, 30.0F);
        if (cooldown > 0) {
            cooldown--;
        }
        if (planning != null) {
            continuePlan(t);
            return;
        }
        if (--thinkIn > 0) {
            return;
        }
        thinkIn = 10;
        double dist = mob.distanceTo(t);
        boolean sheltered = sheltered(t);
        if (mob.isArmed() && cooldown <= 0 && dist <= 28.0D) {
            mob.getNavigation().stop();
            planning = plan(t);
            continuePlan(t);
            return;
        }
        if (dist > 21.0D || (!sheltered && dist > 18.0D && !mob.isArmed())) {
            mob.getNavigation().moveTo(t, 1.0D);
        } else if (dist < 9.0D) {
            Vec3 away = DefaultRandomPos.getPosAway(mob, 12, 5, t.position());
            if (away != null) {
                mob.getNavigation().moveTo(away.x, away.y, away.z, 1.2D);
            }
        } else {
            mob.getNavigation().stop();
        }
    }

    private boolean sheltered(LivingEntity t) {
        Level level = t.level();
        BlockPos p = t.blockPosition();
        int walls = 0;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            if (level.getBlockState(p.relative(d).above()).blocksMotion()) {
                walls++;
            }
        }
        boolean roof = level.getBlockState(p.above(2)).blocksMotion();
        boolean hidden = !TacticsUtil.clear(level, mob.getEyePosition(), t.getEyePosition(), mob);
        return walls >= 2 || roof || hidden;
    }

    private static final int AIMS_PER_TICK = 2;

    private static final class Planning {
        final LivingEntity target;
        final Vec3 start;
        final Vec3 base;
        final List<Vec3> aims;
        final List<Monster> allies;
        Throw best;
        double bestScore = -1.0E9D;
        int next;

        Planning(LivingEntity target, Vec3 start, Vec3 base, List<Vec3> aims, List<Monster> allies) {
            this.target = target;
            this.start = start;
            this.base = base;
            this.aims = aims;
            this.allies = allies;
        }
    }

    private Planning plan(LivingEntity t) {
        Level level = mob.level();
        Vec3 start = new Vec3(mob.getX(), mob.getEyeY() + 0.4D, mob.getZ());
        Vec3 eye = mob.getEyePosition();
        Vec3 teye = t.getEyePosition();
        Vec3 base = t.position();
        boolean visible = TacticsUtil.clear(level, eye, teye, mob);
        List<Monster> allies = level.getEntitiesOfClass(Monster.class, new AABB(base, base).inflate(40.0D),
                e -> e != mob && e.isAlive());

        List<Vec3> aims = new ArrayList<>();
        aims.add(base);
        double a0 = mob.getRandom().nextDouble() * Math.PI * 2.0D;
        for (int i = 0; i < 6; i++) {
            double a = a0 + i * Math.PI / 3.0D;
            aims.add(base.add(Math.cos(a) * 2.5D, 0.0D, Math.sin(a) * 2.5D));
        }
        if (!visible) {
            BlockHitResult hit = level.clip(new ClipContext(eye, teye, ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, mob));
            if (hit.getType() == HitResult.Type.BLOCK) {
                Vec3 dir = teye.subtract(eye).normalize();
                aims.add(hit.getLocation().subtract(dir.scale(1.2D)));
            }
        }

        return new Planning(t, start, base, aims, allies);
    }

    private void continuePlan(LivingEntity t) {
        Planning p = planning;
        if (p.target != t || !mob.isArmed()) {
            planning = null;
            return;
        }
        for (int done = 0; done < AIMS_PER_TICK && p.next < p.aims.size(); done++) {
            evaluate(p, p.next++);
            if (p.bestScore >= 0.0D) {
                p.next = p.aims.size();
            }
        }
        if (p.next < p.aims.size()) {
            return;
        }
        planning = null;
        if (p.best != null) {
            startWindup(p.best);
            return;
        }
        repositionForAngle(t);
        thinkIn = 25;
    }

    private void evaluate(Planning p, int i) {
        Throw th = solve(mob.level(), p.start, p.aims.get(i));
        if (th == null) {
            return;
        }
        int near = 0;
        for (Monster m : p.allies) {
            if (m.isAlive() && m.position().distanceToSqr(th.impact()) < ALLY_RADIUS * ALLY_RADIUS) {
                near++;
            }
        }
        if (near >= 3) {
            return;
        }
        double score = -near * 3.0D - th.impact().distanceTo(p.base) * 0.8D + (i == 0 ? 0.5D : 0.0D);
        if (score > p.bestScore) {
            p.bestScore = score;
            p.best = th;
        }
    }

    private Throw solve(Level level, Vec3 start, Vec3 aim) {
        if (aim.distanceTo(mob.position()) < MIN_IMPACT_DIST - 3.0D) {
            return null;
        }
        double dx = aim.x - start.x;
        double dy = aim.y - start.y;
        double dz = aim.z - start.z;
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        int n0 = Mth.clamp((int) (horizontal / 0.5D), 10, 36);
        double c = G / (1.0D - D);
        int[] options = {n0, n0 + 8, n0 + 16, n0 + 26};
        for (int n : options) {
            double s = (1.0D - Math.pow(D, n)) / (1.0D - D);
            double vx = dx / s;
            double vz = dz / s;
            double a = (dy + c * n) / s;
            double vy = a - c + G;
            Vec3 prev = start;
            Vec3 impact = null;
            int hitTick = n;
            for (int from = 0; from < n && impact == null; from += ARC_STEP) {
                int to = Math.min(n, from + ARC_STEP);
                Vec3 end = arcPoint(start, vx, a, vz, c, to);
                if (trace(level, prev, end).getType() != HitResult.Type.BLOCK) {
                    prev = end;
                    continue;
                }
                for (int k = from + 1; k <= to; k++) {
                    Vec3 p = arcPoint(start, vx, a, vz, c, k);
                    BlockHitResult r = trace(level, prev, p);
                    if (r.getType() == HitResult.Type.BLOCK) {
                        impact = r.getLocation();
                        hitTick = k;
                        break;
                    }
                    prev = p;
                }
            }
            if (impact == null) {
                impact = prev;
            }
            if (impact.distanceTo(aim) > 3.0D) {
                continue;
            }
            if (impact.distanceTo(mob.position()) < MIN_IMPACT_DIST) {
                continue;
            }
            return new Throw(start, new Vec3(vx, vy, vz), Math.max(20, hitTick + 14), impact, aim);
        }
        return null;
    }

    private static final int ARC_STEP = 2;

    private static Vec3 arcPoint(Vec3 start, double vx, double a, double vz, double c, int k) {
        double sk = (1.0D - Math.pow(D, k)) / (1.0D - D);
        return new Vec3(start.x + vx * sk, start.y + a * sk - c * k, start.z + vz * sk);
    }

    private BlockHitResult trace(Level level, Vec3 from, Vec3 to) {
        return level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mob));
    }

    private void repositionForAngle(LivingEntity t) {
        Level level = mob.level();
        BlockPos best = null;
        double bestScore = -1.0E9D;
        for (int i = 0; i < 8; i++) {
            double ang = mob.getRandom().nextDouble() * Math.PI * 2.0D;
            double rad = 4.0D + mob.getRandom().nextDouble() * 7.0D;
            int x = Mth.floor(mob.getX() + Math.cos(ang) * rad);
            int z = Mth.floor(mob.getZ() + Math.sin(ang) * rad);
            BlockPos g = Ground.groundAt(level, x, z, mob.getBlockY());
            if (g == null) {
                continue;
            }
            double d = Math.sqrt(g.distToCenterSqr(t.getX(), t.getY(), t.getZ()));
            if (d < 10.0D || d > 22.0D) {
                continue;
            }
            double score = (g.getY() - mob.getY()) * 1.5D - Math.abs(d - 15.0D) * 0.2D;
            if (score > bestScore) {
                bestScore = score;
                best = g;
            }
        }
        if (best != null && TacticsUtil.reachable(mob, best)) {
            mob.getNavigation().moveTo(best.getX() + 0.5D, best.getY(), best.getZ() + 0.5D, 1.1D);
        } else if (mob.distanceTo(t) > 14.0D) {
            mob.getNavigation().moveTo(t, 1.0D);
        }
    }

    private void startWindup(Throw th) {
        pending = th;
        windup = WINDUP_TICKS;
        mob.setWindingUp(true);
        Danger.blast(mob, th.impact(), 6.0D, WINDUP_TICKS + th.fuse());
        mob.getNavigation().stop();
        if (mob.level() instanceof ServerLevel fuseLevel) {
            com.example.zombietactics.sound.VoiceMixer.emit(fuseLevel, com.example.zombietactics.sound.ModSounds.BOMBER_FUSE,
                    mob.getEyePosition(), 1.0F, 1.0F);
        }
    }

    private void tickWindup(LivingEntity t) {
        mob.getNavigation().stop();
        Vec3 aim = pending != null ? pending.aim() : (t != null ? t.position() : mob.position());
        mob.getLookControl().setLookAt(aim.x, aim.y + 1.0D, aim.z, 40.0F, 40.0F);
        TacticsUtil.faceSmooth(mob, aim, 30.0F);
        if (mob.level() instanceof ServerLevel sl && windup % 2 == 0) {
            sl.sendParticles(ParticleTypes.FLAME, mob.getX(), mob.getEyeY() + 0.9D, mob.getZ(), 2, 0.15D, 0.1D, 0.15D,
                    0.01D);
            sl.sendParticles(ParticleTypes.SMOKE, mob.getX(), mob.getEyeY() + 1.0D, mob.getZ(), 3, 0.15D, 0.1D, 0.15D,
                    0.02D);
        }
        windup--;
        if (windup <= 0 && pending != null) {
            release(pending);
        } else if (pending == null) {
            windup = -1;
            mob.setWindingUp(false);
        }
    }

    private void release(Throw th) {
        windup = -1;
        pending = null;
        mob.setWindingUp(false);
        if (!mob.isArmed() || !mob.hasTnt()) {
            return;
        }
        PrimedTnt tnt = new PrimedTnt(mob.level(), th.start().x, th.start().y, th.start().z, mob);
        tnt.setDeltaMovement(th.velocity());
        tnt.setFuse(th.fuse());
        tnt.addTag(com.example.zombietactics.ZombieTactics.BOMBER_TNT_TAG);
        mob.level().addFreshEntity(tnt);
        Danger.blast(mob, th.impact(), 6.0D, th.fuse() + 2);
        if (mob.level() instanceof ServerLevel throwLevel) {
            com.example.zombietactics.sound.VoiceMixer.emit(throwLevel, com.example.zombietactics.sound.ModSounds.BOMBER_THROW,
                    mob.getEyePosition(), 1.0F, 1.0F);
        }
        mob.swing(InteractionHand.MAIN_HAND);
        mob.setArmed(false);
        mob.rearmAfter(110);
        mob.consumeTnt();
        LivingEntity t = mob.getTarget();
        cooldown = t != null && sheltered(t) ? 55 : 90;
        startEvade(th.impact(), Math.min(th.fuse() + 10, 70));
    }

    private void fumble() {
        windup = -1;
        pending = null;
        mob.setWindingUp(false);
        if (!mob.isArmed() || !mob.hasTnt()) {
            return;
        }
        PrimedTnt tnt = new PrimedTnt(mob.level(), mob.getX(), mob.getY() + 0.5D, mob.getZ(), mob);
        tnt.setDeltaMovement(0.0D, 0.15D, 0.0D);
        tnt.setFuse(40);
        Danger.blast(mob, mob.position(), 6.0D, 42);
        tnt.addTag(com.example.zombietactics.ZombieTactics.BOMBER_TNT_TAG);
        mob.level().addFreshEntity(tnt);
        mob.setArmed(false);
        mob.rearmAfter(220);
        mob.consumeTnt();
        cooldown = 100;
        startEvade(mob.position(), 45);
    }

    private void startEvade(Vec3 impact, int ticks) {
        evadeTicks = ticks;
        evadeSpot = null;
        moveRepath = 0;
        LivingEntity t = mob.getTarget();
        Level level = mob.level();
        double bestScore = -1.0E9D;
        for (int i = 0; i < 10; i++) {
            double ang = mob.getRandom().nextDouble() * Math.PI * 2.0D;
            double rad = 6.0D + mob.getRandom().nextDouble() * 7.0D;
            int x = Mth.floor(mob.getX() + Math.cos(ang) * rad);
            int z = Mth.floor(mob.getZ() + Math.sin(ang) * rad);
            BlockPos g = Ground.groundAt(level, x, z, mob.getBlockY());
            if (g == null) {
                continue;
            }
            Vec3 gp = Vec3.atBottomCenterOf(g);
            double score = Math.min(gp.distanceTo(impact), 18.0D);
            if (t != null) {
                double toTarget = gp.distanceTo(t.position());
                if (toTarget < 9.0D) {
                    score -= 12.0D;
                }
                Vec3 oldDir = mob.position().subtract(t.position()).multiply(1.0D, 0.0D, 1.0D);
                Vec3 newDir = gp.subtract(t.position()).multiply(1.0D, 0.0D, 1.0D);
                double lo = oldDir.length();
                double ln = newDir.length();
                if (lo > 1.0E-3D && ln > 1.0E-3D) {
                    double cross = Math.abs(oldDir.x * newDir.z - oldDir.z * newDir.x) / (lo * ln);
                    score += cross * 5.0D;
                }
            }
            if (score > bestScore) {
                bestScore = score;
                evadeSpot = g;
            }
        }
        if (evadeSpot != null && !TacticsUtil.reachable(mob, evadeSpot)) {
            evadeSpot = null;
        }
    }

    private void tickEvade() {
        evadeTicks--;
        LivingEntity t = mob.getTarget();
        if (t != null) {
            mob.getLookControl().setLookAt(t, 30.0F, 30.0F);
        }
        if (--moveRepath > 0) {
            return;
        }
        moveRepath = 10;
        if (evadeSpot != null) {
            if (mob.distanceToSqr(evadeSpot.getX() + 0.5D, evadeSpot.getY(), evadeSpot.getZ() + 0.5D) > 2.25D) {
                mob.getNavigation().moveTo(evadeSpot.getX() + 0.5D, evadeSpot.getY(), evadeSpot.getZ() + 0.5D, 1.25D);
            } else {
                mob.getNavigation().stop();
            }
        } else {
            Vec3 away = DefaultRandomPos.getPosAway(mob, 12, 5, t != null ? t.position() : mob.position());
            if (away != null) {
                mob.getNavigation().moveTo(away.x, away.y, away.z, 1.25D);
            }
        }
    }
}
