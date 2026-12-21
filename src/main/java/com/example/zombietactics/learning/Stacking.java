package com.example.zombietactics.learning;

import com.example.zombietactics.Ground;
import com.example.zombietactics.Settings;
import com.example.zombietactics.SquadManager;
import com.example.zombietactics.ZombieAgent;
import com.example.zombietactics.ZombieAgent.StackRole;
import com.example.zombietactics.variant.ArcherZombie;
import com.example.zombietactics.variant.BomberZombie;
import com.example.zombietactics.variant.ClimberZombie;
import com.example.zombietactics.variant.SuicideZombie;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class Stacking {
    private static final Map<ServerLevel, Stacking> MANAGERS = new IdentityHashMap<>();

    static final double STEP = 1.95;
    static final double JUMP = 1.15;
    static final int MAX_LEVELS = 3;
    private static final int FALL_GRACE = 100;

    public static Stacking of(ServerLevel level) {
        return MANAGERS.computeIfAbsent(level, Stacking::new);
    }

    public static void clearAll() {
        MANAGERS.clear();
    }

    public record Barrier(BlockPos base, BlockPos dest, int height) {}

    public static final class Job {
        public final BlockPos base;
        public final BlockPos dest;
        public final Vec3 baseCenter;
        public final List<ZombieAgent> builders = new ArrayList<>();
        public final List<ZombieAgent> queue = new ArrayList<>();
        @Nullable
        public ZombieAgent climber;
        public final Vec3 stage;
        public final long created;
        public long lastBoard;
        public long climberBoarded;
        public int boardDelay;
        public int hopDelay;
        public int crossed;
        public boolean done;

        Job(Barrier b, Vec3 stage, long now) {
            this.base = b.base();
            this.dest = b.dest();
            this.baseCenter = Vec3.atBottomCenterOf(b.base());
            this.stage = stage;
            this.created = now;
            this.lastBoard = now;
        }
    }

    private final ServerLevel level;
    private final List<Job> jobs = new ArrayList<>();

    private Stacking(ServerLevel level) {
        this.level = level;
    }

    public int jobCount() {
        return jobs.size();
    }

    public static boolean canStack(Zombie z) {
        return !z.isBaby() && !(z instanceof ClimberZombie) && !(z instanceof ArcherZombie)
                && !(z instanceof BomberZombie) && !(z instanceof SuicideZombie);
    }

    public void tick(SquadManager mgr, long now) {
        Iterator<Job> it = jobs.iterator();
        while (it.hasNext()) {
            Job j = it.next();
            if (!valid(j, now)) {
                release(j, now);
                it.remove();
                continue;
            }
            perch(j);
            if (now % 5 == 0) {
                advance(j, now);
            }
            if (j.done) {
                release(j, now);
                it.remove();
            }
        }
        if (now % 20 == 3) {
            scan(mgr, now);
        }
    }

    private boolean valid(Job j, long now) {
        for (ZombieAgent b : j.builders) {
            if (!b.alive() || now < b.stunUntil || b.stackJob != j) {
                return false;
            }
        }
        j.queue.removeIf(q -> !q.alive() || q.stackJob != j);
        if (j.climber != null && (!j.climber.alive() || j.climber.stackJob != j)) {
            j.climber = null;
        }
        return now - j.created < 1800;
    }

    private void release(Job j, long now) {
        List<ZombieAgent> all = new ArrayList<>(j.builders);
        all.addAll(j.queue);
        if (j.climber != null) {
            all.add(j.climber);
        }
        for (ZombieAgent a : all) {
            if (a.perched) {
                a.pyramidFallUntil = now + FALL_GRACE;
            }
            if (a.stackJob == j) {
                a.stackJob = null;
            }
            a.stackRole = StackRole.NONE;
            a.perched = false;
            a.stuck = 0;
            a.stackCooldown = Math.max(a.stackCooldown, now + 100);
            if (a.alive()) {
                a.zombie.getNavigation().stop();
            }
        }
    }

    private void scan(SquadManager mgr, long now) {
        Map<BlockPos, Optional<BlockPos>> columns = new HashMap<>();
        for (ZombieAgent a : mgr.agents.values()) {
            if (!a.alive()) {
                continue;
            }
            Zombie z = a.zombie;
            if (a.stackJob != null || a.squad == null || now < a.stackCooldown || now < a.stunUntil || !canStack(z)
                    || !z.onGround() || z.isPassenger() || z.isInWater()) {
                a.stuck = 0;
                continue;
            }
            Vec3 goal = a.squad.goalOf(a);
            if (goal == null) {
                a.stuck = 0;
                a.lastSample = z.position();
                continue;
            }
            double d = Math.hypot(goal.x - z.getX(), goal.z - z.getZ());
            double moved = a.lastSample == null ? 99.0 : z.position().distanceTo(a.lastSample);
            a.lastSample = z.position();
            if (d <= 3.5 || d >= 26.0 || moved >= 0.6) {
                a.stuck = 0;
                continue;
            }
            a.stuck++;
            double iq = a.squad.iq;
            if (a.stuck < 2 + (int) Math.round((1.0 - iq) * 3.0)) {
                continue;
            }
            Barrier b = findBarrier(z, goal, columns);
            if (b == null) {
                continue;
            }
            Profile p = a.squad.profile(level);
            double skill = stackSkill(p, b, z, goal);
            observe(p, b, z, goal);
            tryForm(mgr, a, b, p, skill, now);
        }
    }

    @Nullable
    public Barrier findBarrier(Zombie z, Vec3 goal) {
        return findBarrier(z, goal, new HashMap<>());
    }

    @Nullable
    private Barrier findBarrier(Zombie z, Vec3 goal, Map<BlockPos, Optional<BlockPos>> columns) {
        double dx = goal.x - z.getX();
        double dz = goal.z - z.getZ();
        double len = Math.hypot(dx, dz);
        if (len < 1.0E-3) {
            return null;
        }
        double baseAng = Math.atan2(dz, dx);
        int zy = z.getBlockY();
        int maxH = (int) Math.floor(JUMP + MAX_LEVELS * STEP);
        for (double off : new double[] {0.0, 0.5, -0.5, 1.0, -1.0, 1.57, -1.57}) {
            double ux = Math.cos(baseAng + off);
            double uz = Math.sin(baseAng + off);
            BlockPos prev = z.blockPosition();
            for (int i = 1; i <= 5; i++) {
                int x = (int) Math.floor(z.getX() + ux * i);
                int zz = (int) Math.floor(z.getZ() + uz * i);
                BlockPos g = columns.computeIfAbsent(new BlockPos(x, zy, zz),
                        k -> Optional.ofNullable(Ground.groundAt(level, k.getX(), k.getZ(), k.getY()))).orElse(null);
                if (g == null) {
                    break;
                }
                int h = g.getY() - zy;
                if (h > maxH) {
                    break;
                }
                if (h >= 2) {
                    double nd = Math.hypot(goal.x - (g.getX() + 0.5), goal.z - (g.getZ() + 0.5));
                    boolean progress = nd < len - 0.5;
                    boolean sameHeight = Math.abs(goal.y - g.getY()) <= 3.5;
                    if (progress && sameHeight && Math.abs(prev.getY() - zy) <= 1) {
                        return new Barrier(prev, g, h);
                    }
                    break;
                }
                if (Math.abs(h) <= 1) {
                    prev = g;
                } else {
                    break;
                }
            }
        }
        return null;
    }

    static int levelsFor(int height) {
        return Math.max(1, (int) Math.ceil((height - JUMP) / STEP));
    }

    private Skill classify(Barrier b, Zombie z, Vec3 goal) {
        boolean elevated = goal.y - z.getY() >= 2.5
                && Math.hypot(goal.x - (b.dest().getX() + 0.5), goal.z - (b.dest().getZ() + 0.5)) < 2.5;
        if (elevated && narrowColumn(b.dest())) {
            return Skill.TOWER;
        }
        int higher = 0;
        int[][] dirs = {{2, 0}, {-2, 0}, {0, 2}, {0, -2}};
        for (int[] d : dirs) {
            BlockPos g = Ground.groundAt(level, z.getBlockX() + d[0], z.getBlockZ() + d[1], z.getBlockY());
            if (g != null && g.getY() - z.getBlockY() >= 2) {
                higher++;
            }
        }
        return higher >= 3 ? Skill.MOAT : Skill.BARRICADE;
    }

    private boolean narrowColumn(BlockPos top) {
        BlockPos under = top.below();
        int solid = 0;
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int[] d : dirs) {
            BlockPos q = under.offset(d[0], 0, d[1]);
            if (!level.getBlockState(q).getCollisionShape(level, q).isEmpty()) {
                solid++;
            }
        }
        return solid <= 1;
    }

    private double stackSkill(@Nullable Profile p, Barrier b, Zombie z, Vec3 goal) {
        if (p == null) {
            return 0.0;
        }
        Skill kind = classify(b, z, goal);
        double general = Math.max(p.skill(Skill.TOWER), Math.max(p.skill(Skill.BARRICADE), p.skill(Skill.MOAT)));
        return 0.65 * p.skill(kind) + 0.35 * general;
    }

    private void observe(@Nullable Profile p, Barrier b, Zombie z, Vec3 goal) {
        if (p == null || !Settings.learning) {
            return;
        }
        Skill kind = classify(b, z, goal);
        boolean madeByPlayer = p.playerWorkNear(b.dest().below(), 1) || p.playerWorkNear(z.blockPosition().below(), 2);
        HordeMind.gain(level, p, kind, madeByPlayer ? 1.0 : 0.35,
                madeByPlayer ? "застряли у его постройки" : "застряли у препятствия");
    }

    private boolean climberNear(SquadManager mgr, Vec3 pos) {
        for (ZombieAgent a : mgr.agents.values()) {
            if (a.alive() && a.zombie instanceof ClimberZombie && a.zombie.position().distanceToSqr(pos) < 16.0 * 16.0) {
                return true;
            }
        }
        return false;
    }

    private void tryForm(SquadManager mgr, ZombieAgent a, Barrier b, @Nullable Profile p, double skill, long now) {
        int need = levelsFor(b.height());
        int cap = skill < 0.35 ? 1 : skill < 0.7 ? 2 : MAX_LEVELS;
        if (skill < 0.04 || need > cap) {
            return;
        }
        Vec3 baseCenter = Vec3.atBottomCenterOf(b.base());
        if (climberNear(mgr, baseCenter)) {
            return;
        }
        if (!headroom(b.base(), need)) {
            return;
        }
        for (Job j : jobs) {
            if (j.base.distSqr(b.base()) <= 9.0 && j.dest.distSqr(b.dest()) <= 9.0) {
                if (j.queue.size() < 8 && a.stackJob == null) {
                    a.stackJob = j;
                    a.stackRole = StackRole.QUEUE;
                    a.stackCell = j.stage;
                    j.queue.add(a);
                }
                return;
            }
        }
        if (level.random.nextDouble() > Math.min(1.0, skill * 1.3)) {
            return;
        }
        List<ZombieAgent> cands = new ArrayList<>();
        for (ZombieAgent c : mgr.agents.values()) {
            if (c.alive() && c.stackJob == null && now >= c.stackCooldown && now >= c.stunUntil && canStack(c.zombie)
                    && !c.zombie.isPassenger() && c.zombie.onGround()
                    && c.zombie.position().distanceToSqr(baseCenter) < 12.0 * 12.0
                    && Math.abs(c.zombie.getY() - baseCenter.y) < 2.5) {
                cands.add(c);
            }
        }
        if (cands.size() < need + 1) {
            return;
        }
        cands.sort((x, y) -> Double.compare(x.zombie.distanceToSqr(baseCenter), y.zombie.distanceToSqr(baseCenter)));
        Vec3 away = new Vec3(b.base().getX() - b.dest().getX(), 0.0, b.base().getZ() - b.dest().getZ());
        away = away.lengthSqr() < 1.0E-4 ? new Vec3(0.0, 0.0, 1.0) : away.normalize();
        Job j = new Job(b, baseCenter.add(away.scale(1.6)), now);
        j.boardDelay = (int) Math.round(40.0 - 32.0 * skill);
        j.hopDelay = (int) Math.round(30.0 - 22.0 * skill);
        for (int i = 0; i < cands.size() && i < need + 8; i++) {
            ZombieAgent c = cands.get(i);
            c.stackJob = j;
            c.stuck = 0;
            c.perched = false;
            c.stackCell = j.stage;
            if (i < need) {
                c.stackRole = StackRole.BUILDER;
                j.builders.add(c);
            } else {
                c.stackRole = StackRole.QUEUE;
                j.queue.add(c);
            }
        }
        jobs.add(j);
        if (p != null) {
            p.lesson("день " + Evolution.day(level) + ": построили пирамиду из " + need + " ярусов");
        }
    }

    private boolean headroom(BlockPos base, int steps) {
        Vec3 c = Vec3.atBottomCenterOf(base);
        return level.noCollision(new AABB(c.x - 0.3, c.y + 0.5, c.z - 0.3, c.x + 0.3, c.y + (steps + 1) * STEP, c.z + 0.3));
    }

    private static double horiz(Zombie z, Vec3 p) {
        return Math.hypot(z.getX() - p.x, z.getZ() - p.z);
    }

    private void advance(Job j, long now) {
        int k = j.builders.size();
        if (!headroom(j.base, k)) {
            j.done = true;
            return;
        }
        boolean ready = true;
        boolean activeFound = false;
        for (int i = 0; i < k; i++) {
            ZombieAgent b = j.builders.get(i);
            if (b.perched) {
                continue;
            }
            ready = false;
            if (activeFound) {
                b.stackCell = j.stage;
                continue;
            }
            activeFound = true;
            if (i == 0) {
                b.stackCell = j.baseCenter;
                if (horiz(b.zombie, j.baseCenter) < 0.7 && b.zombie.onGround()) {
                    b.perched = true;
                }
            } else if (!j.builders.get(i - 1).perched) {
                b.stackCell = j.stage;
            } else {
                b.stackCell = j.baseCenter;
                if (horiz(b.zombie, j.baseCenter) < 1.7 && b.zombie.onGround() && now - j.lastBoard >= j.boardDelay) {
                    b.perched = true;
                    j.lastBoard = now;
                }
            }
        }
        if (ready) {
            if (j.climber == null) {
                ZombieAgent next = null;
                double bd = Double.MAX_VALUE;
                for (ZombieAgent q : j.queue) {
                    double d = q.zombie.distanceToSqr(j.baseCenter);
                    if (d < bd) {
                        bd = d;
                        next = q;
                    }
                }
                if (next != null) {
                    j.queue.remove(next);
                    j.climber = next;
                    next.stackRole = StackRole.CLIMBER;
                }
            }
            ZombieAgent c = j.climber;
            if (c != null) {
                if (!c.perched) {
                    c.stackCell = j.baseCenter;
                    if (horiz(c.zombie, j.baseCenter) < 1.7 && c.zombie.onGround() && now - j.lastBoard >= j.boardDelay) {
                        c.perched = true;
                        j.lastBoard = now;
                        j.climberBoarded = now;
                    }
                } else if (now - j.climberBoarded >= j.hopDelay) {
                    hop(j, c, now);
                }
            }
        }
        for (ZombieAgent q : j.queue) {
            q.stackCell = j.stage;
        }
        if (j.climber == null && j.queue.isEmpty()) {
            j.done = true;
        }
    }

    private void hop(Job j, ZombieAgent c, long now) {
        Zombie r = c.zombie;
        if (j.dest.getY() - r.getY() > 1.3) {
            drop(j, c, now);
            return;
        }
        Vec3 d = Vec3.atBottomCenterOf(j.dest);
        if (!level.noCollision(r, r.getDimensions(r.getPose()).makeBoundingBox(d))) {
            j.done = true;
            return;
        }
        AABB cell = new AABB(j.dest).inflate(-0.1);
        boolean occupied = !level.getEntitiesOfClass(LivingEntity.class, cell, e -> e != r && e.isAlive()).isEmpty();
        if (occupied) {
            if (now - j.climberBoarded > 160) {
                drop(j, c, now);
            }
            return;
        }
        r.moveTo(d.x, d.y, d.z, r.getYRot(), r.getXRot());
        r.setDeltaMovement(0.0, 0.1, 0.0);
        r.getNavigation().stop();
        r.fallDistance = 0.0F;
        c.perched = false;
        c.stackRole = StackRole.NONE;
        c.stackJob = null;
        c.stackCooldown = now + 200;
        c.stuck = 0;
        j.climber = null;
        j.crossed++;
    }

    private void drop(Job j, ZombieAgent c, long now) {
        if (c.perched) {
            c.pyramidFallUntil = now + FALL_GRACE;
        }
        c.perched = false;
        c.stackRole = StackRole.NONE;
        c.stackJob = null;
        c.stackCooldown = now + 60;
        j.climber = null;
    }

    private void perch(Job j) {
        int k = j.builders.size();
        if (k == 0) {
            return;
        }
        ZombieAgent f = j.builders.get(0);
        if (f.perched) {
            Vec3 m = f.zombie.getDeltaMovement();
            f.zombie.setDeltaMovement(0.0, m.y, 0.0);
        }
        for (int i = 1; i < k; i++) {
            ZombieAgent b = j.builders.get(i);
            if (b.perched) {
                snapOn(b.zombie, j.builders.get(i - 1).zombie);
            }
        }
        ZombieAgent c = j.climber;
        if (c != null && c.perched) {
            snapOn(c.zombie, j.builders.get(k - 1).zombie);
        }
    }

    private static void snapOn(Zombie rider, Zombie under) {
        AABB bb = under.getBoundingBox();
        rider.setPos(under.getX(), bb.maxY + 0.001, under.getZ());
        rider.setDeltaMovement(0.0, 0.0, 0.0);
        rider.setOnGround(true);
        rider.fallDistance = 0.0F;
        rider.getNavigation().stop();
    }

    public void onHit(ZombieAgent a, boolean killed, boolean projectile, float damage) {
        Job j = a.stackJob;
        if (j == null) {
            return;
        }
        long now = level.getGameTime();
        double chance = killed ? 1.0 : (projectile ? 0.5 : 0.3) * Math.min(1.0, 0.35 + damage / 8.0);
        int idx = j.builders.indexOf(a);
        if (idx >= 0) {
            if (!killed && level.random.nextDouble() >= chance) {
                return;
            }
            boolean anyAbove = false;
            for (int i = idx + 1; i < j.builders.size(); i++) {
                ZombieAgent r = j.builders.get(i);
                if (r.perched) {
                    knockOff(r, i, now);
                    anyAbove = true;
                }
            }
            if (j.climber != null && j.climber.perched) {
                knockOff(j.climber, j.builders.size(), now);
                anyAbove = true;
            }
            if (anyAbove || killed) {
                j.done = true;
            }
        } else if (a == j.climber && a.perched) {
            if (killed || level.random.nextDouble() < chance) {
                knockOff(a, j.builders.size(), now);
                j.climber = null;
            }
        }
    }

    private void knockOff(ZombieAgent r, int levelIndex, long now) {
        r.perched = false;
        r.pyramidFallUntil = now + FALL_GRACE;
        r.stackRole = StackRole.NONE;
        r.stackJob = null;
        r.stackCooldown = now + 80;
        r.stuck = 0;
        r.zombie.setDeltaMovement((level.random.nextDouble() - 0.5) * 0.3, 0.05, (level.random.nextDouble() - 0.5) * 0.3);
        double stunChance = Math.min(0.85, 0.40 + 0.15 * levelIndex);
        if (level.random.nextDouble() < stunChance) {
            stun(r, 40 + level.random.nextInt(60) + 15 * levelIndex);
        }
    }

    public static void stun(ZombieAgent a, int ticks) {
        Zombie z = a.zombie;
        long now = z.level().getGameTime();
        a.stunUntil = Math.max(a.stunUntil, now + ticks);
        z.getNavigation().stop();
        z.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ticks, 6, false, false));
        if (z.level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.CRIT, z.getX(), z.getEyeY() + 0.2, z.getZ(), 10, 0.3, 0.1, 0.3, 0.05);
        }
    }
}
