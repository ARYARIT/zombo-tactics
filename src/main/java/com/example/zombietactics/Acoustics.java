package com.example.zombietactics;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;

public final class Acoustics {
    private static final double MAX_LOSS_DB = 80.0;
    private static final int CELL = 8;
    private static final long PORTAL_TTL = 100;
    private static final double PORTAL_MAX_OFFSET = 4.0;

    private record Blast(long tick, @Nullable Vec3 pos) {}

    private static final Map<Level, Blast> BLASTS = new IdentityHashMap<>();

    private record PortalCell(long tick, List<BlockPos> portals) {}

    public record Reverb(double factor, double size) {}

    private record ReverbCell(long tick, Reverb reverb) {}

    private static final Reverb NO_REVERB = new Reverb(0.0, 0.0);
    private static final long REVERB_TTL = 200;
    private static final int REVERB_RANGE = 24;
    private static final double[][] RAYS = {{1, 0}, {0.7071, 0.7071}, {0, 1}, {-0.7071, 0.7071}, {-1, 0},
            {-0.7071, -0.7071}, {0, -1}, {0.7071, -0.7071}};

    private static final Map<Level, Map<Long, ReverbCell>> REVERBS = new IdentityHashMap<>();

    private static final Map<Level, Map<Long, PortalCell>> PORTALS = new IdentityHashMap<>();

    private Acoustics() {}

    public static void reset() {
        PORTALS.clear();
        REVERBS.clear();
        BLASTS.clear();
    }

    public static void explosion(Level level, @Nullable Vec3 pos) {
        BLASTS.put(level, new Blast(level.getGameTime(), pos));
    }

    private static boolean isOpenDoor(BlockState s) {
        return s.hasProperty(BlockStateProperties.OPEN) && s.getValue(BlockStateProperties.OPEN)
                && (s.getBlock() instanceof DoorBlock || s.getBlock() instanceof TrapDoorBlock
                        || s.getBlock() instanceof FenceGateBlock || s.is(BlockTags.DOORS) || s.is(BlockTags.TRAPDOORS)
                        || s.is(BlockTags.FENCE_GATES));
    }

    public static double blockLossDb(Level level, BlockPos pos, BlockState s) {
        if (s.isAir()) {
            return 0.0;
        }
        if (isOpenDoor(s)) {
            return 0.5;
        }
        if (s.is(BlockTags.WOOL) || s.is(BlockTags.WOOL_CARPETS)) {
            return 10.0;
        }
        if (s.is(BlockTags.LEAVES)) {
            return 8.0;
        }
        if (s.is(Blocks.IRON_BARS)) {
            return 0.5;
        }
        if (s.is(Tags.Blocks.GLASS_BLOCKS) || s.is(Tags.Blocks.GLASS_PANES)) {
            return 3.0;
        }
        if (s.is(BlockTags.DOORS) || s.is(BlockTags.TRAPDOORS) || s.is(BlockTags.PLANKS) || s.is(BlockTags.LOGS)
                || s.is(BlockTags.WOODEN_FENCES) || s.is(BlockTags.FENCE_GATES) || s.is(BlockTags.WOODEN_SLABS)
                || s.is(BlockTags.WOODEN_STAIRS)) {
            return 3.0;
        }
        if (s.getFluidState().is(FluidTags.WATER)) {
            return 1.5;
        }
        if (s.getCollisionShape(level, pos).isEmpty()) {
            return 0.0;
        }
        return 7.0;
    }

    public static double lossDb(Level level, Vec3 from, Vec3 to) {
        return VoxelRay.sum(level, from, to, Acoustics::blockLossDb, MAX_LOSS_DB, MAX_LOSS_DB);
    }

    private static double lossDb(Level level, Vec3 from, Vec3 to, double limit) {
        return VoxelRay.sum(level, from, to, Acoustics::blockLossDb, Math.min(limit, MAX_LOSS_DB), MAX_LOSS_DB);
    }

    public record Path(double loss, @Nullable Vec3 apparent) {}

    public static double bestLossDb(Level level, Vec3 from, Vec3 to) {
        return bestPath(level, from, to).loss();
    }

    public static Path bestPath(Level level, Vec3 from, Vec3 to) {
        double direct = lossDb(level, from, to);
        if (direct < 4.0) {
            return new Path(direct, null);
        }
        double best = direct;
        Vec3 apparent = null;
        double base = from.distanceTo(to);
        for (BlockPos portal : portalsNear(level, from, to)) {
            Vec3 pc = Vec3.atCenterOf(portal);
            double detour = from.distanceTo(pc) + pc.distanceTo(to) - base;
            if (detour > 14.0) {
                continue;
            }
            double fixed = detour + 1.0 + portalExtraDb(level.getBlockState(portal));
            if (fixed >= best) {
                continue;
            }
            double first = lossDb(level, from, pc, best - fixed);
            if (first + fixed >= best) {
                continue;
            }
            double l = first + lossDb(level, pc, to, best - fixed - first) + fixed;
            if (l < best) {
                best = l;
                apparent = pc;
            }
            if (best < 4.0) {
                break;
            }
        }
        return new Path(best, apparent);
    }

    private static double portalExtraDb(BlockState s) {
        if (isOpenDoor(s)) {
            return 0.0;
        }
        return s.is(Blocks.IRON_BARS) ? 0.5 : 3.0;
    }

    private static boolean isPortal(BlockState s) {
        if (s.isAir()) {
            return false;
        }
        if (isOpenDoor(s)) {
            return true;
        }
        if (s.canOcclude()) {
            return false;
        }
        return s.is(Tags.Blocks.GLASS_BLOCKS) || s.is(Tags.Blocks.GLASS_PANES) || s.is(Blocks.IRON_BARS);
    }

    private static long cellKey(int cx, int cy, int cz) {
        return ((long) cx & 0x3FFFFFFL) << 38 | ((long) cz & 0x3FFFFFFL) << 12 | ((long) cy & 0xFFFL);
    }

    private static List<BlockPos> portalsNear(Level level, Vec3 from, Vec3 to) {
        List<BlockPos> out = new ArrayList<>();
        Map<Long, PortalCell> cache = PORTALS.computeIfAbsent(level, k -> new HashMap<>());
        if (cache.size() > 3000) {
            cache.clear();
        }
        long now = level.getGameTime();
        double len = from.distanceTo(to);
        int samples = Math.max(1, (int) Math.ceil(len / 4.0));
        Set<Long> visited = new HashSet<>();
        Set<BlockPos> added = new HashSet<>();
        for (int i = 0; i <= samples; i++) {
            Vec3 pt = from.lerp(to, (double) i / samples);
            int cx = Math.floorDiv((int) Math.floor(pt.x), CELL);
            int cy = Math.floorDiv((int) Math.floor(pt.y), CELL);
            int cz = Math.floorDiv((int) Math.floor(pt.z), CELL);
            double lx = pt.x - cx * CELL;
            double ly = pt.y - cy * CELL;
            double lz = pt.z - cz * CELL;
            for (int dx = -1; dx <= 1; dx++) {
                if (dx == -1 && lx >= PORTAL_MAX_OFFSET || dx == 1 && CELL - lx >= PORTAL_MAX_OFFSET) {
                    continue;
                }
                for (int dy = -1; dy <= 1; dy++) {
                    if (dy == -1 && ly >= PORTAL_MAX_OFFSET || dy == 1 && CELL - ly >= PORTAL_MAX_OFFSET) {
                        continue;
                    }
                    for (int dz = -1; dz <= 1; dz++) {
                        if (dz == -1 && lz >= PORTAL_MAX_OFFSET || dz == 1 && CELL - lz >= PORTAL_MAX_OFFSET) {
                            continue;
                        }
                        long key = cellKey(cx + dx, cy + dy, cz + dz);
                        if (!visited.add(key)) {
                            continue;
                        }
                        PortalCell cell = cache.get(key);
                        if (cell == null || now - cell.tick() > PORTAL_TTL) {
                            cell = scanCell(level, cx + dx, cy + dy, cz + dz, now);
                            cache.put(key, cell);
                        }
                        for (BlockPos p : cell.portals()) {
                            if (!added.contains(p) && distanceToSegment(Vec3.atCenterOf(p), from, to) <= PORTAL_MAX_OFFSET) {
                                added.add(p);
                                out.add(p);
                            }
                        }
                    }
                }
            }
        }
        return out;
    }

    private static PortalCell scanCell(Level level, int cx, int cy, int cz, long now) {
        List<BlockPos> list = new ArrayList<>();
        LevelChunk chunk = level.getChunkSource().getChunkNow((cx * CELL) >> 4, (cz * CELL) >> 4);
        int section = level.getSectionIndex(cy * CELL);
        if (chunk == null || section < 0 || section >= level.getSectionsCount()
                || chunk.getSection(section).hasOnlyAir() || !chunk.getSection(section).maybeHas(Acoustics::isPortal)) {
            return new PortalCell(now, list);
        }
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int x = 0; x < CELL; x++) {
            for (int y = 0; y < CELL; y++) {
                for (int z = 0; z < CELL; z++) {
                    m.set(cx * CELL + x, cy * CELL + y, cz * CELL + z);
                    if (isPortal(chunk.getBlockState(m))) {
                        list.add(m.immutable());
                    }
                }
            }
        }
        return new PortalCell(now, list);
    }

    private static double distanceToSegment(Vec3 p, Vec3 a, Vec3 b) {
        Vec3 ab = b.subtract(a);
        double l2 = ab.lengthSqr();
        if (l2 < 1e-6) {
            return p.distanceTo(a);
        }
        double t = Math.max(0.0, Math.min(1.0, p.subtract(a).dot(ab) / l2));
        return p.distanceTo(a.add(ab.scale(t)));
    }

    private static boolean solidAt(Level level, BlockPos pos) {
        return !level.hasChunkAt(pos) || !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    public static Reverb reverb(Level level, Vec3 pos) {
        BlockPos bp = BlockPos.containing(pos);
        Map<Long, ReverbCell> cache = REVERBS.computeIfAbsent(level, k -> new HashMap<>());
        if (cache.size() > 4000) {
            cache.clear();
        }
        long now = level.getGameTime();
        long key = ((long) (bp.getX() >> 2) & 0x3FFFFFFL) << 38 | ((long) (bp.getZ() >> 2) & 0x3FFFFFFL) << 12
                | ((long) (bp.getY() >> 2) & 0xFFFL);
        ReverbCell cell = cache.get(key);
        if (cell != null && now - cell.tick() <= REVERB_TTL) {
            return cell.reverb();
        }
        Reverb r = computeReverb(level, bp);
        cache.put(key, new ReverbCell(now, r));
        return r;
    }

    private static Reverb computeReverb(Level level, BlockPos origin) {
        if (!level.hasChunkAt(origin) || level.canSeeSky(origin)) {
            return NO_REVERB;
        }
        BlockPos head = origin.above();
        if (solidAt(level, head)) {
            return NO_REVERB;
        }
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        boolean ceiling = false;
        for (int i = 1; i <= 16; i++) {
            m.set(head.getX(), head.getY() + i, head.getZ());
            if (solidAt(level, m)) {
                ceiling = true;
                break;
            }
        }
        if (!ceiling) {
            return NO_REVERB;
        }
        int hits = 0;
        double sum = 0.0;
        for (double[] d : RAYS) {
            double dist = REVERB_RANGE;
            for (int i = 1; i <= REVERB_RANGE; i++) {
                m.set(head.getX() + (int) Math.round(d[0] * i), head.getY(), head.getZ() + (int) Math.round(d[1] * i));
                if (solidAt(level, m)) {
                    dist = i;
                    hits++;
                    break;
                }
            }
            sum += dist;
        }
        double enclosure = hits / 8.0;
        double size = sum / 8.0;
        if (enclosure < 0.75 || size < 2.0) {
            return new Reverb(0.0, size);
        }
        return new Reverb(enclosure * Math.min(1.0, (size - 2.0) / 4.0), size);
    }

    public static double caveFactor(Level level, Vec3 pos) {
        return reverb(level, pos).factor();
    }

    private static boolean waterAt(Level level, BlockPos pos) {
        return level.getFluidState(pos).is(FluidTags.WATER);
    }

    public static double maskDb(Level level, Vec3 ear, Vec3 mouth) {
        return maskDb(level, ear, mouth, Long.MIN_VALUE);
    }

    public static double maskDb(Level level, Vec3 ear, Vec3 mouth, long eventTick) {
        double m = 0.0;
        BlockPos ep = BlockPos.containing(ear);
        if (level.isThundering() && level.canSeeSky(ep)) {
            m = 12.0;
        } else if (level.isRainingAt(ep)) {
            m = 6.0;
        }
        BlockPos feet = BlockPos.containing(mouth).below();
        if (waterAt(level, feet) || waterAt(level, feet.north()) || waterAt(level, feet.south())
                || waterAt(level, feet.east()) || waterAt(level, feet.west())
                || waterAt(level, feet.above()) || waterAt(level, feet.above().north())
                || waterAt(level, feet.above().south()) || waterAt(level, feet.above().east())
                || waterAt(level, feet.above().west())) {
            m += 5.0;
        }
        Blast blast = BLASTS.get(level);
        if (blast != null) {
            long age = level.getGameTime() - blast.tick();
            boolean isTheExplosion = eventTick != Long.MIN_VALUE && eventTick - blast.tick() >= 0
                    && eventTick - blast.tick() <= 1;
            if (!isTheExplosion && age >= 0 && age < 80
                    && (blast.pos() == null || blast.pos().distanceToSqr(ear) < 48.0 * 48.0)) {
                m += 15.0 * (1.0 - age / 80.0);
            }
        }
        return m;
    }

    public static double localizationError(double dist, double lossDb) {
        double base = dist <= 5.0 ? 0.1 * dist : 0.5 + 0.225 * (dist - 5.0);
        return base * (1.0 + lossDb / 15.0);
    }
}
