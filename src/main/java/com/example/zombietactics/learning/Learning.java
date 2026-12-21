package com.example.zombietactics.learning;

import com.example.zombietactics.Ground;
import com.example.zombietactics.Settings;
import com.example.zombietactics.Squad;
import com.example.zombietactics.TacticStats.Outcome;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class Learning {
    public enum DeathKind {
        PROJECTILE("стрелы"), MELEE("ближний бой"), FALL("падение"), DROWN("утопление"), FIRE("огонь и лава"),
        EXPLOSION("взрывы"), OTHER("прочее");

        public final String label;

        DeathKind(String label) {
            this.label = label;
        }
    }

    private Learning() {}

    public static DeathKind kindOf(DamageSource src) {
        if (src.is(DamageTypeTags.IS_PROJECTILE)) {
            return DeathKind.PROJECTILE;
        }
        if (src.is(DamageTypeTags.IS_EXPLOSION)) {
            return DeathKind.EXPLOSION;
        }
        if (src.is(DamageTypeTags.IS_FIRE)) {
            return DeathKind.FIRE;
        }
        if (src.is(DamageTypeTags.IS_FALL)) {
            return DeathKind.FALL;
        }
        if (src.is(DamageTypeTags.IS_DROWNING)) {
            return DeathKind.DROWN;
        }
        if (src.getEntity() instanceof Player) {
            return DeathKind.MELEE;
        }
        return DeathKind.OTHER;
    }

    public static int enclosure(Level level, Player p) {
        Vec3 eye = p.getEyePosition();
        int hit = 0;
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4.0;
            Vec3 to = eye.add(Math.cos(a) * 3.0, 0.0, Math.sin(a) * 3.0);
            if (level.clip(new ClipContext(eye, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p))
                    .getType() == HitResult.Type.BLOCK) {
                hit++;
            }
        }
        return hit;
    }

    private static boolean roofed(Level level, BlockPos pos) {
        for (int dy = 2; dy <= 5; dy++) {
            BlockPos q = pos.above(dy);
            if (!level.getBlockState(q).getCollisionShape(level, q).isEmpty()) {
                return true;
            }
        }
        return false;
    }

    public static boolean indoors(Level level, Player p) {
        return roofed(level, p.blockPosition()) && enclosure(level, p) >= 3;
    }

    public static boolean covered(Level level, Player p) {
        return roofed(level, p.blockPosition()) || enclosure(level, p) >= 4;
    }

    public static boolean isDoor(BlockState s) {
        return s.is(BlockTags.DOORS) || s.is(BlockTags.FENCE_GATES) || s.is(BlockTags.TRAPDOORS);
    }

    private static boolean isUpperHalf(BlockState s) {
        return s.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                && s.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER;
    }

    private static boolean free(Level level, BlockPos p) {
        return level.getBlockState(p).getCollisionShape(level, p).isEmpty() && level.getFluidState(p).isEmpty();
    }

    private static boolean solid(Level level, BlockPos p) {
        return !level.getBlockState(p).getCollisionShape(level, p).isEmpty();
    }

    public static boolean isPassage(Level level, BlockPos feet) {
        if (!free(level, feet) || !free(level, feet.above()) || !solid(level, feet.below())) {
            return false;
        }
        boolean x = solid(level, feet.east()) && solid(level, feet.west())
                && solid(level, feet.above().east()) && solid(level, feet.above().west());
        boolean z = solid(level, feet.north()) && solid(level, feet.south())
                && solid(level, feet.above().north()) && solid(level, feet.above().south());
        return x || z;
    }

    @Nullable
    public static BlockPos nearPassage(Level level, BlockPos center, int r) {
        BlockPos best = null;
        double bd = Double.MAX_VALUE;
        for (int dx = -r; dx <= r; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -r; dz <= r; dz++) {
                    BlockPos p = center.offset(dx, dy, dz);
                    double d = p.distSqr(center);
                    if (d < bd && isPassage(level, p)) {
                        bd = d;
                        best = p;
                    }
                }
            }
        }
        return best;
    }

    @Nullable
    public static BlockPos nearDoor(Level level, BlockPos center, int r) {
        BlockPos best = null;
        double bd = Double.MAX_VALUE;
        for (int dx = -r; dx <= r; dx++) {
            for (int dy = -1; dy <= 2; dy++) {
                for (int dz = -r; dz <= r; dz++) {
                    BlockPos p = center.offset(dx, dy, dz);
                    if (isDoor(level.getBlockState(p))) {
                        if (isUpperHalf(level.getBlockState(p))) {
                            p = p.below();
                        }
                        double d = p.distSqr(center);
                        if (d < bd) {
                            bd = d;
                            best = p;
                        }
                    }
                }
            }
        }
        return best;
    }

    public static void sight(ServerLevel level, Squad squad, Player player, long now) {
        if (!Settings.learning) {
            return;
        }
        Profile p = HordeMind.profile(level, player);
        boolean inside = indoors(level, player);
        if (inside) {
            p.noteBase(player.blockPosition());
        }
        Vec3 here = player.position();
        if (p.lastSightPos != null && now - p.lastSightTick <= 100 && p.lastIndoors != inside) {
            Vec3 mid = p.lastSightPos.add(here).scale(0.5);
            BlockPos at = BlockPos.containing(mid);
            BlockPos door = nearDoor(level, at, 3);
            BlockPos gap = door != null ? null : nearPassage(level, at, 3);
            BlockPos exit = door != null ? door : gap;
            if (exit != null && p.noteExit(exit, now, 0.3, door == null)) {
                HordeMind.gain(level, p, Skill.BACKDOOR, 0.7,
                        door != null ? "видели, как игрок проходит через дверь" : "видели, как игрок проходит в проём без двери");
            }
        }
        p.lastSightPos = here;
        p.lastSightTick = now;
        p.lastIndoors = inside;
        if (p.base != null && p.baseConf >= 0.3) {
            BlockPos door = nearDoor(level, player.blockPosition(), 2);
            if (door != null && door.distSqr(p.base) < 24.0 * 24.0 && p.noteExit(door, now, 0.1)) {
                HordeMind.gain(level, p, Skill.BACKDOOR, 0.4, "заметили выход из дома");
            }
        }
    }

    public static void lostSight(ServerLevel level, Squad squad, long now) {
        if (!Settings.learning || squad.knownPlayer == null) {
            return;
        }
        Profile p = HordeMind.profile(level, squad.knownPlayer);
        BlockPos lost = BlockPos.containing(squad.lastVisualPos);
        BlockPos door = nearDoor(level, lost, 3);
        boolean open = false;
        if (door == null) {
            door = nearPassage(level, lost, 3);
            open = true;
        }
        if (door == null) {
            return;
        }
        p.noteExit(door, now, 0.3, open);
        if (HordeMind.gain(level, p, Skill.BACKDOOR, 0.8, "игрок ушёл через дверь")) {
            HordeMind.get(level).setDirty();
        }
    }

    public static void lured(ServerLevel level, Squad squad) {
        if (!Settings.learning || squad.knownPlayer == null) {
            return;
        }
        Profile p = HordeMind.profile(level, squad.knownPlayer);
        HordeMind.gain(level, p, Skill.LURE, 0.9, "пришли на шум, а там пусто");
    }

    public static void analyzeRaid(ServerLevel level, Squad s, Outcome outcome, double reward, int initial, int losses,
                                   Map<DeathKind, Integer> deaths, long now) {
        if (!Settings.learning || s.knownPlayer == null) {
            return;
        }
        Profile p = HordeMind.profile(level, s.knownPlayer);
        double[] t = p.tactics.computeIfAbsent(s.tactic, k -> new double[2]);
        t[0] += 1.0;
        t[1] += reward;
        p.lastTactic = s.tactic;

        if (initial >= 3 && now - p.lastRaidTick > 2400L) {
            p.lastRaidTick = now;
            p.raids++;
            if (outcome == Outcome.PLAYER_KILLED) {
                p.kills++;
            }
            double cap = Evolution.skillCap(Evolution.day(level));
            p.coordination = Math.max(p.coordination, Math.min(cap, p.coordination + 0.015 * (1.0 - p.coordination)));
        }

        int total = 0;
        for (int n : deaths.values()) {
            total += n;
        }
        if (total >= 2) {
            int shot = deaths.getOrDefault(DeathKind.PROJECTILE, 0);
            int fell = deaths.getOrDefault(DeathKind.FALL, 0) + deaths.getOrDefault(DeathKind.DROWN, 0);
            int burnt = deaths.getOrDefault(DeathKind.FIRE, 0) + deaths.getOrDefault(DeathKind.EXPLOSION, 0);
            int melee = deaths.getOrDefault(DeathKind.MELEE, 0);
            if (shot >= 2 && shot * 10 >= total * 4) {
                HordeMind.gain(level, p, Skill.COVER_FIRE, 0.6 + 0.4 * shot / total, "много потерь от стрел");
            }
            if (fell >= 2) {
                HordeMind.gain(level, p, Skill.MOAT, 0.5 + 0.5 * Math.min(1.0, fell / 4.0), "падали и тонули");
            }
            if (burnt >= 2) {
                p.lesson("потери от огня и взрывов: " + burnt);
            }
            if (melee * 10 >= total * 6 && s.tactic == com.example.zombietactics.Tactic.SWARM) {
                p.lesson("толпа в лоб гибнет в ближнем бою: пора искать обходы");
            }
        }
        HordeMind.get(level).setDirty();
    }

    public static List<BlockPos> ambushPosts(ServerLevel level, Profile p, Vec3 squadPos, int count) {
        List<BlockPos> out = new ArrayList<>();
        if (count <= 0 || p.exits.isEmpty()) {
            return out;
        }
        p.exits.removeIf(e -> level.hasChunkAt(e.pos) && !(e.open ? isPassage(level, e.pos) : isDoor(level.getBlockState(e.pos)) && !isUpperHalf(level.getBlockState(e.pos))));
        List<Profile.Exit> usable = new ArrayList<>();
        for (Profile.Exit e : p.exits) {
            if (e.conf >= 0.25) {
                usable.add(e);
            }
        }
        usable.sort(Comparator.comparingDouble((Profile.Exit e) -> -e.pos.distToCenterSqr(squadPos)));
        Vec3 home = p.base != null ? Vec3.atCenterOf(p.base) : squadPos;
        for (Profile.Exit e : usable) {
            if (out.size() >= count) {
                break;
            }
            BlockPos best = null;
            double bd = -1.0;
            int[][] dirs = {{2, 0}, {-2, 0}, {0, 2}, {0, -2}, {3, 3}, {-3, 3}, {3, -3}, {-3, -3}};
            for (int[] d : dirs) {
                BlockPos g = Ground.groundAt(level, e.pos.getX() + d[0], e.pos.getZ() + d[1], e.pos.getY());
                if (g == null) {
                    continue;
                }
                double dist = Vec3.atCenterOf(g).distanceToSqr(home);
                if (dist > bd) {
                    bd = dist;
                    best = g;
                }
            }
            if (best != null) {
                out.add(best);
            }
        }
        return out;
    }

    public static boolean hasAmbushExits(Profile p) {
        for (Profile.Exit e : p.exits) {
            if (e.conf >= 0.25) {
                return true;
            }
        }
        return false;
    }
}
