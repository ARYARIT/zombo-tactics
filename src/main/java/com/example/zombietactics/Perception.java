package com.example.zombietactics;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;

public final class Perception {
    public record Heard(Player player, Vec3 pos, double distance, boolean loud, double db, double loss) {}

    private Perception() {}

    public static double blockOpacity(Level level, BlockPos pos, BlockState s) {
        if (s.isAir()) {
            return 0.0;
        }
        if (s.is(Blocks.TINTED_GLASS)) {
            return 0.6;
        }
        if (s.is(Tags.Blocks.GLASS_BLOCKS) || s.is(Tags.Blocks.GLASS_PANES) || s.is(Blocks.IRON_BARS)) {
            return 0.1;
        }
        if (s.is(BlockTags.LEAVES)) {
            return 0.3;
        }
        if (s.is(Blocks.COBWEB)) {
            return 0.4;
        }
        if (s.is(BlockTags.ICE)) {
            return 0.35;
        }
        if (s.is(BlockTags.FENCES) || s.is(BlockTags.FENCE_GATES)) {
            return 0.12;
        }
        if (s.getFluidState().is(FluidTags.WATER)) {
            return 0.1;
        }
        if (s.getFluidState().is(FluidTags.LAVA)) {
            return 0.5;
        }
        if (s.getCollisionShape(level, pos).isEmpty()) {
            return 0.0;
        }
        return 1.0;
    }

    public static double opacity(Level level, Vec3 from, Vec3 to) {
        return VoxelRay.sum(level, from, to, Perception::blockOpacity, 1.0, 1.0);
    }

    private static boolean isFoliage(BlockState s) {
        return s.is(BlockTags.LEAVES) || s.is(Blocks.TALL_GRASS) || s.is(Blocks.LARGE_FERN) || s.is(Blocks.FERN)
                || s.is(Blocks.COBWEB) || s.is(Blocks.SWEET_BERRY_BUSH);
    }

    public static boolean foliageOnPath(Level level, Vec3 from, Vec3 to) {
        double dist = from.distanceTo(to);
        if (dist < 0.01) {
            return false;
        }
        Vec3 dir = to.subtract(from).scale(1.0 / dist);
        BlockPos start = BlockPos.containing(from);
        BlockPos end = BlockPos.containing(to);
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (double t = 0.1; t < dist; t += 0.25) {
            cursor.set(from.x + dir.x * t, from.y + dir.y * t, from.z + dir.z * t);
            if (!level.hasChunkAt(cursor)) {
                return false;
            }
            if (isFoliage(level.getBlockState(cursor))) {
                return true;
            }
        }
        return false;
    }

    public record Zones(double centralHalf, double centralRange, double mainHalf, double mainRange,
                        double periphHalf, double periphRange, boolean moving, boolean dark, String note) {}

    private static final Map<UUID, double[]> MOTION = new HashMap<>();

    public static void reset() {
        MOTION.clear();
        ZONES.clear();
    }

    private static double[] motion(Player p, Level level) {
        long now = level.getGameTime();
        double[] m = MOTION.get(p.getUUID());
        if (m == null) {
            m = new double[] {p.getX(), p.getY(), p.getZ(), now, 0.0, 0.0};
            MOTION.put(p.getUUID(), m);
            return m;
        }
        long dt = now - (long) m[3];
        if (dt > 0) {
            boolean stale = dt > 40;
            m[4] = stale ? 0.0 : Math.hypot(p.getX() - m[0], p.getZ() - m[2]) / dt;
            m[5] = stale ? 0.0 : Math.abs(p.getY() - m[1]) / dt;
            m[0] = p.getX();
            m[1] = p.getY();
            m[2] = p.getZ();
            m[3] = now;
        }
        return m;
    }

    public static double horizontalSpeed(Player p, Level level) {
        return motion(p, level)[4];
    }

    private static boolean holdsLight(Player p) {
        for (ItemStack st : new ItemStack[] {p.getMainHandItem(), p.getOffhandItem()}) {
            if (st.getItem() instanceof BlockItem bi && bi.getBlock().defaultBlockState().getLightEmission() > 0) {
                return true;
            }
        }
        return false;
    }

    private static boolean isBush(BlockState s) {
        return s.is(BlockTags.LEAVES) || s.is(Blocks.TALL_GRASS) || s.is(Blocks.LARGE_FERN) || s.is(Blocks.FERN)
                || s.is(Blocks.SWEET_BERRY_BUSH);
    }

    private static boolean inBush(Player p, Level level) {
        return isBush(level.getBlockState(p.blockPosition()))
                || isBush(level.getBlockState(BlockPos.containing(p.getEyePosition())));
    }

    private static double lerp(double a, double b, double t) {
        return a + (b - a) * t;
    }

    private record CachedZones(long tick, Level level, Player player, Zones zones) {}

    private static final Map<UUID, CachedZones> ZONES = new HashMap<>();

    public static Zones zones(Player p, Level level) {
        long now = level.getGameTime();
        CachedZones cached = ZONES.get(p.getUUID());
        if (cached != null && cached.tick() == now && cached.level() == level && cached.player() == p) {
            return cached.zones();
        }
        Zones fresh = computeZones(p, level);
        ZONES.put(p.getUUID(), new CachedZones(now, level, p, fresh));
        return fresh;
    }

    private static Zones computeZones(Player p, Level level) {
        double[] m = motion(p, level);
        boolean airborne = !p.onGround() && !p.isInWater() && !p.getAbilities().flying;
        boolean moving = m[4] > 0.1 || m[5] > 0.1 || airborne;
        double t = p.isSprinting() ? 1.0 : (m[4] > 0.03 || moving ? 0.5 : 0.0);

        int light = level.getMaxLocalRawBrightness(p.blockPosition());
        boolean dark = light < 7;
        boolean ownLight = holdsLight(p);

        double cH = 22.5;
        double mH = 57.5;
        double pH = 80.0;
        double cR;
        double mR;
        double pR;
        String cond;
        if (!dark) {
            cR = lerp(35, 45, t);
            mR = lerp(28, 36, t);
            pR = lerp(12, 18, t);
            cond = "день";
        } else if (ownLight) {
            mH = 47.5;
            cR = lerp(31, 37, t);
            mR = lerp(25, 30, t);
            pR = lerp(10, 15, t);
            cond = "темно, но со светом в руках";
        } else {
            mH = 47.5;
            cR = lerp(13, 20, t);
            mR = lerp(10, 16, t);
            pR = lerp(5, 8, t);
            cond = "темно";
        }
        if (!moving) {
            pR = 0.0;
        }
        double stealth = 1.0;
        if (p.isCrouching()) {
            stealth *= 0.5;
            cond += ", присед";
        }
        if (inBush(p, level)) {
            stealth *= 0.5;
            cond += ", в кустах";
        }
        stealth = Math.max(0.4, stealth);
        if (p.isInvisible()) {
            stealth *= 0.25;
            cond += ", невидим";
        }
        cond += moving ? (p.isSprinting() ? ", бег" : ", движется") : ", стоит";
        double env = 1.0;
        if (p.isUnderWater()) {
            env = 0.6;
            cond += ", под водой";
        } else if (level.isThundering() && level.canSeeSky(p.blockPosition())) {
            env = 0.65;
            cond += ", гроза";
        } else if (level.isRainingAt(p.blockPosition())) {
            env = 0.8;
            cond += ", дождь";
        }
        stealth *= env * Settings.SIGHT_BOOST;
        return new Zones(cH, cR * stealth, mH, mR * stealth, pH, pR * stealth, moving, dark, cond);
    }

    public static double visibility(Zombie z, Player p, Level level, double focus) {
        Vec3 eye = z.getEyePosition();
        Vec3 chest = p.position().add(0.0, p.getBbHeight() * 0.5, 0.0);
        double dist = eye.distanceTo(chest);
        Zones zn = zones(p, level);
        double range;
        if (dist <= Settings.PERIPHERAL_RANGE) {
            range = Math.max(zn.mainRange() * focus, Settings.PERIPHERAL_RANGE);
        } else {
            if (dist > Math.max(zn.centralRange(), zn.mainRange()) * focus) {
                return 0.0;
            }
            Vec3 look = z.getViewVector(1.0F);
            double cos = Math.max(-1.0, Math.min(1.0, look.dot(chest.subtract(eye).normalize())));
            double ang = Math.toDegrees(Math.acos(cos));
            if (ang <= zn.centralHalf()) {
                range = zn.centralRange();
            } else if (ang <= zn.mainHalf()) {
                range = zn.mainRange();
            } else if (ang <= zn.periphHalf()) {
                range = zn.periphRange();
            } else {
                return 0.0;
            }
            range *= focus;
            if (dist > range) {
                return 0.0;
            }
        }
        double op = opacity(level, eye, p.getEyePosition());
        if (op > 0.0) {
            op = Math.min(op, opacity(level, eye, chest));
        }
        double exposure = 1.0;
        if (op >= 1.0) {
            if (dist > Settings.LOW_SIGHT_RANGE) {
                return 0.0;
            }
            op = opacity(level, eye, p.position().add(0.0, 0.2, 0.0));
            if (op >= 1.0) {
                return 0.0;
            }
            exposure = 0.6;
        }
        double ratio = Math.min(1.0, dist / range);
        double near = 1.0 - 0.7 * ratio * ratio;
        return (1.0 - op) * near * exposure;
    }

    @Nullable
    public static Player see(ZombieAgent a, ServerLevel level, List<? extends Player> players) {
        Player best = null;
        double bv = 0.0;
        double focus = a.alerted(level.getGameTime()) ? Settings.ALERT_BOOST : 1.0;
        for (Player p : players) {
            double v = visibility(a.zombie, p, level, focus);
            if (v > bv) {
                bv = v;
                best = p;
            }
        }
        a.lastVisibility = bv;
        a.glimpse = bv > 0.0 ? best : null;
        if (bv > 0.0 && best != null) {
            double gain = bv;
            if (best.isCrouching() && foliageOnPath(level, a.zombie.getEyePosition(), best.getEyePosition())) {
                gain *= 0.4;
            }
            Zones zn = zones(best, level);
            if (zn.dark() && !zn.moving()) {
                gain *= 0.6;
            }
            a.awareness = Math.min(1.5, a.awareness + gain);
        } else {
            a.awareness = Math.max(0.0, a.awareness - 0.25);
        }
        return best != null && a.awareness >= 1.0 && bv > 0.05 ? best : null;
    }

    private static List<? extends Player> loudestFirst(ZombieAgent a, List<? extends Player> players) {
        List<Player> speaking = new ArrayList<>();
        for (Player p : players) {
            if (VoiceHearing.active(p.getUUID()) != null) {
                speaking.add(p);
            }
        }
        if (speaking.size() > 1) {
            speaking.sort(Comparator.comparingDouble((Player p) -> -loudness(a, p)));
        }
        return speaking;
    }

    private static double loudness(ZombieAgent a, Player p) {
        VoiceHearing.Sample s = VoiceHearing.active(p.getUUID());
        return s == null ? -1000.0 : s.db() - 20.0 * Math.log10(Math.max(1.0, a.zombie.distanceTo(p)));
    }

    @Nullable
    public static Heard hear(ZombieAgent a, ServerLevel level, List<? extends Player> players) {
        if (!VoiceHearing.available) {
            return null;
        }
        double boost = Settings.HEARING_BOOST * (a.alerted(level.getGameTime()) ? Settings.ALERT_BOOST : 1.0);
        for (Player p : loudestFirst(a, players)) {
            VoiceHearing.Sample s = VoiceHearing.active(p.getUUID());
            if (s == null) {
                continue;
            }
            Vec3 ear = a.zombie.getEyePosition();
            Vec3 mouth = p.getEyePosition();
            double dist = ear.distanceTo(mouth);
            if (dist > s.range() * boost) {
                continue;
            }
            double mask = Acoustics.maskDb(level, ear, mouth);
            if (s.db() - mask < Settings.VOICE_FLOOR_DB) {
                continue;
            }
            Acoustics.Path path = Acoustics.bestPath(level, mouth, ear);
            double loss = path.loss();
            double db = s.db() - loss - mask;
            if (db < Settings.VOICE_FLOOR_DB) {
                continue;
            }
            double range = Math.min(s.range(), VoiceHearing.rangeForDb(db, s.whisper())) * boost;
            if (dist > range) {
                continue;
            }
            boolean loud = !s.whisper() && db >= Settings.VOICE_LOUD_DB - 14.0;
            double err = Acoustics.localizationError(dist, loss)
                    * (1.0 + (Settings.caveEcho ? Math.min(Acoustics.caveFactor(level, mouth), Acoustics.caveFactor(level, ear)) : 0.0));
            double ox = (a.zombie.getRandom().nextDouble() - 0.5) * 2.0 * err;
            double oz = (a.zombie.getRandom().nextDouble() - 0.5) * 2.0 * err;
            Vec3 where = path.apparent() != null ? path.apparent() : p.position();
            return new Heard(p, where.add(ox, 0.0, oz), dist, loud, db, loss);
        }
        return null;
    }
}
