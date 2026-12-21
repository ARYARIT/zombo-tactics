package com.example.zombietactics.variant;

import com.example.zombietactics.Danger;
import com.example.zombietactics.Ground;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StainedGlassPaneBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public class SuicideGoal extends Goal {
    private enum Mode { STALK, FLANK, CHARGE }

    private static final double CHARGE_DIST = 6.0D;
    private static final int FLANK_LIMIT = 140;
    private static final int RAMP_TICKS = 60;
    private static final int MAX_CHARGE = RAMP_TICKS;
    private static final double CHARGE_START = 0.75D;
    private static final double CHARGE_MAX = 1.85D;
    private static final int SMASH_CHARGE = 20;
    private static final int FAST_CHARGE = 40;

    private final SuicideZombie mob;
    private Mode mode = Mode.STALK;
    private boolean seen;
    private int unseen;
    private int seenIn;
    private int flankTicks;
    private int flankSide = 1;
    private int charge;
    private int repath;
    private int breakCooldown;

    public SuicideGoal(SuicideZombie mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        LivingEntity t = mob.getTarget();
        return mob.isFusing() || (t != null && t.isAlive());
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        mob.setAggressive(true);
        mode = Mode.STALK;
        charge = 0;
        unseen = 0;
        flankTicks = 0;
        seenIn = 0;
        flankSide = mob.getRandom().nextBoolean() ? 1 : -1;
    }

    @Override
    public void stop() {
        mob.setAggressive(false);
        mob.getNavigation().stop();
    }

    @Override
    public void tick() {
        LivingEntity t = mob.getTarget();
        if (t == null) {
            return;
        }
        mob.getLookControl().setLookAt(t, 40.0F, 40.0F);
        double dist = mob.distanceTo(t);
        boolean isPlayer = t instanceof Player;
        if (--seenIn <= 0) {
            seenIn = 5;
            seen = isPlayer && playerSees((Player) t);
            unseen = seen ? 0 : unseen + 5;
        }
        if (mode != Mode.CHARGE) {
            if (!isPlayer || dist < CHARGE_DIST) {
                mode = Mode.CHARGE;
            } else if (seen && mode == Mode.STALK) {
                mode = Mode.FLANK;
                flankTicks = 0;
                flankSide = mob.getRandom().nextBoolean() ? 1 : -1;
            } else if (!seen && mode == Mode.FLANK && unseen >= 20) {
                mode = Mode.STALK;
            }
            if (mode == Mode.FLANK && ++flankTicks > FLANK_LIMIT) {
                mode = Mode.CHARGE;
            }
            if (mode == Mode.STALK && !seen && dist <= 16.0D && inRear((Player) t)) {
                mode = Mode.CHARGE;
            }
        }
        switch (mode) {
            case STALK -> circle((Player) t, dist, 12.0D, 20.0D, 0.85D);
            case FLANK -> circle((Player) t, dist, 9.0D, 14.0D, 1.0D);
            case CHARGE -> charge(t, dist);
        }
    }

    private boolean playerSees(Player p) {
        Vec3 to = mob.getEyePosition().subtract(p.getEyePosition());
        double len = to.length();
        if (len > 48.0D || len < 1.0E-3D) {
            return len < 1.0E-3D;
        }
        if (p.getLookAngle().dot(to.scale(1.0D / len)) < 0.5D) {
            return false;
        }
        return p.hasLineOfSight(mob);
    }

    private static Vec3 lookXZ(Player p) {
        double yaw = Math.toRadians(p.getYRot());
        return new Vec3(-Math.sin(yaw), 0.0D, Math.cos(yaw));
    }

    private boolean inRear(Player p) {
        Vec3 look = lookXZ(p);
        Vec3 to = new Vec3(mob.getX() - p.getX(), 0.0D, mob.getZ() - p.getZ());
        double len = to.length();
        return len > 1.0E-3D && look.dot(to.scale(1.0D / len)) < -0.35D;
    }

    private void circle(Player p, double dist, double rMin, double rMax, double speed) {
        if (--repath > 0) {
            return;
        }
        repath = 8;
        Vec3 look = lookXZ(p);
        double rear = Math.atan2(-look.z, -look.x);
        double now = Math.atan2(mob.getZ() - p.getZ(), mob.getX() - p.getX());
        double delta = rear - now;
        while (delta > Math.PI) {
            delta -= Math.PI * 2.0D;
        }
        while (delta < -Math.PI) {
            delta += Math.PI * 2.0D;
        }
        double step = Math.abs(delta) > 2.8D ? 0.9D * flankSide : Mth.clamp(delta, -0.9D, 0.9D);
        double ang = now + step;
        double r = Mth.clamp(dist, rMin, rMax);
        int x = Mth.floor(p.getX() + Math.cos(ang) * r);
        int z = Mth.floor(p.getZ() + Math.sin(ang) * r);
        BlockPos g = Ground.groundAt(mob.level(), x, z, mob.getBlockY());
        if (g != null) {
            mob.getNavigation().moveTo(g.getX() + 0.5D, g.getY(), g.getZ() + 0.5D, speed);
        } else {
            mob.getNavigation().moveTo(p, speed);
        }
    }

    private void charge(LivingEntity t, double dist) {
        charge = Math.min(charge + 1, MAX_CHARGE);
        if (charge == 1) {
            if (mob.level() instanceof ServerLevel chargeLevel) {
                com.example.zombietactics.sound.VoiceMixer.emit(chargeLevel,
                        com.example.zombietactics.sound.ModSounds.SUICIDE_CHARGE, mob.getEyePosition(), 1.3F, 1.0F);
            }
        }
        double ramp = Math.min(1.0D, charge / (double) RAMP_TICKS);
        double speed = CHARGE_START + (CHARGE_MAX - CHARGE_START) * ramp * ramp;
        boolean pathOk = true;
        if (--repath <= 0) {
            repath = 3;
            pathOk = mob.getNavigation().moveTo(t, speed);
            if (!pathOk) {
                ramStraight(t, speed);
            }
        }
        if (breakCooldown > 0) {
            breakCooldown--;
        } else if ((mob.horizontalCollision || !pathOk) && charge >= SMASH_CHARGE) {
            breakAhead(t);
        }
        if (mob.distanceToSqr(t) < 10.0D * 10.0D) {
            Danger.blast(mob, t.position(), com.example.zombietactics.Settings.suicideBlast * 1.7D, 10);
        }
        if (!mob.isFusing() && mob.distanceToSqr(t) < 2.6D * 2.6D) {
            mob.startFuse(charge >= FAST_CHARGE ? 4 : 10);
        }
    }

    private static boolean breakable(BlockState s) {
        return s.is(BlockTags.WOODEN_DOORS) || s.is(BlockTags.WOODEN_TRAPDOORS) || s.is(BlockTags.FENCE_GATES)
                || s.is(BlockTags.IMPERMEABLE) || s.is(Blocks.GLASS_PANE) || s.getBlock() instanceof StainedGlassPaneBlock;
    }

    private boolean canGrief(Level level) {
        return level instanceof ServerLevel && level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING);
    }

    private void ramStraight(LivingEntity t, double speed) {
        Level level = mob.level();
        if (!canGrief(level)) {
            return;
        }
        Vec3 eye = mob.getEyePosition();
        BlockHitResult hit = level.clip(new ClipContext(eye, t.getEyePosition(), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, mob));
        if (hit.getType() != HitResult.Type.BLOCK || hit.getLocation().distanceTo(eye) > 24.0D
                || !breakable(level.getBlockState(hit.getBlockPos()))) {
            return;
        }
        Vec3 loc = hit.getLocation();
        if (mob.distanceToSqr(loc.x, mob.getY(), loc.z) < 2.2D * 2.2D && charge >= SMASH_CHARGE) {
            smash(hit.getBlockPos());
        } else {
            mob.getMoveControl().setWantedPosition(loc.x, mob.getY(), loc.z, speed);
        }
    }

    private void breakAhead(LivingEntity t) {
        Level level = mob.level();
        if (!canGrief(level)) {
            return;
        }
        double dx = t.getX() - mob.getX();
        double dz = t.getZ() - mob.getZ();
        Path path = mob.getNavigation().getPath();
        if (path != null && !path.isDone()) {
            Vec3 next = path.getNextEntityPos(mob);
            dx = next.x - mob.getX();
            dz = next.z - mob.getZ();
        }
        double len = Math.sqrt(dx * dx + dz * dz);
        if (len < 1.0E-3D) {
            return;
        }
        dx /= len;
        dz /= len;
        for (double step : new double[] {0.7D, 1.3D}) {
            for (int h = 0; h <= 1; h++) {
                BlockPos p = BlockPos.containing(mob.getX() + dx * step, mob.getY() + h + 0.2D, mob.getZ() + dz * step);
                if (breakable(level.getBlockState(p))) {
                    smash(p);
                    return;
                }
            }
        }
    }

    private void smash(BlockPos p) {
        mob.level().destroyBlock(p, true, mob);
        mob.swing(InteractionHand.MAIN_HAND);
        breakCooldown = 10;
    }
}
