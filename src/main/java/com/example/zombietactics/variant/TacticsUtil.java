package com.example.zombietactics.variant;

import com.example.zombietactics.Ground;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class TacticsUtil {
    private TacticsUtil() {}

    public static boolean isNight(Level level) {
        return !level.isDay() || level.isThundering();
    }

    public static boolean clear(Level level, Vec3 from, Vec3 to, Entity ctx) {
        return level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, ctx))
                .getType() == HitResult.Type.MISS;
    }

    public static boolean allyInLine(Mob self, LivingEntity target, Vec3 from, Vec3 to) {
        AABB box = new AABB(from, to).inflate(1.0D);
        List<Monster> near = self.level().getEntitiesOfClass(Monster.class, box,
                e -> e != self && e != target && e.isAlive());
        return allyInLine(near, from, to);
    }

    public static boolean allyInLine(List<? extends Entity> allies, Vec3 from, Vec3 to) {
        for (Entity e : allies) {
            if (e.getBoundingBox().inflate(0.3D).clip(from, to).isPresent()) {
                return true;
            }
        }
        return false;
    }

    public static double lateral(Vec3 a, Vec3 b, Vec3 p) {
        double abx = b.x - a.x;
        double abz = b.z - a.z;
        double len2 = abx * abx + abz * abz;
        if (len2 < 1.0E-6D) {
            return -1.0D;
        }
        double t = ((p.x - a.x) * abx + (p.z - a.z) * abz) / len2;
        if (t <= 0.0D || t >= 1.0D) {
            return -1.0D;
        }
        double cx = a.x + abx * t;
        double cz = a.z + abz * t;
        return Math.sqrt((p.x - cx) * (p.x - cx) + (p.z - cz) * (p.z - cz));
    }

    public static void faceSmooth(Mob mob, Vec3 at, float maxStep) {
        double dx = at.x - mob.getX();
        double dz = at.z - mob.getZ();
        if (dx * dx + dz * dz < 1.0E-4D) {
            return;
        }
        float want = (float) (Mth.atan2(dz, dx) * (180.0D / Math.PI)) - 90.0F;
        float yaw = Mth.approachDegrees(mob.getYRot(), want, maxStep);
        mob.setYRot(yaw);
        mob.yBodyRot = yaw;
        mob.yHeadRot = yaw;
    }

    public static boolean walkable(Level level, Mob mob, double dirX, double dirZ, double dist) {
        int x = Mth.floor(mob.getX() + dirX * dist);
        int z = Mth.floor(mob.getZ() + dirZ * dist);
        BlockPos g = Ground.groundAt(level, x, z, mob.getBlockY());
        return g != null && g.getY() <= mob.getBlockY() && g.getY() >= mob.getBlockY() - 1;
    }

    public static boolean inMeleeRange(Mob mob, LivingEntity target) {
        return mob.getBoundingBox().inflate(0.83D, 0.0D, 0.83D).intersects(target.getBoundingBox());
    }

    public static boolean reachable(Mob mob, BlockPos pos) {
        Path p = mob.getNavigation().createPath(pos, 1);
        return p != null && p.canReach();
    }
}
