package com.example.zombietactics;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;

public final class Noise {
    public record Event(long id, Vec3 pos, double radius, boolean sharp, @Nullable UUID source, long tick,
                        @Nullable ResourceLocation sound, float volume, float pitch, @Nullable SoundSource category) {}

    private static final Map<ServerLevel, List<Event>> EVENTS = new IdentityHashMap<>();
    private static final long KEEP_TICKS = 40;
    private static final int MAX_EVENTS = 400;
    private static long nextId = 1;

    private Noise() {}

    public static void clear() {
        EVENTS.clear();
    }

    public static long lastId() {
        return nextId - 1;
    }

    public static void emit(ServerLevel level, Vec3 pos, double radius, boolean sharp, @Nullable UUID source) {
        emit(level, pos, radius, sharp, source, null, 1.0F, 1.0F, null);
    }

    public static void emit(ServerLevel level, Vec3 pos, double radius, boolean sharp, @Nullable UUID source,
                            @Nullable ResourceLocation sound, float volume, float pitch, @Nullable SoundSource category) {
        if (radius < 0.5) {
            return;
        }
        long now = level.getGameTime();
        List<Event> list = EVENTS.computeIfAbsent(level, k -> new ArrayList<>());
        list.removeIf(e -> now - e.tick() > KEEP_TICKS);
        if (list.size() > MAX_EVENTS) {
            list.subList(0, list.size() - MAX_EVENTS).clear();
        }
        UUID src = source;
        for (int i = 0; i < list.size(); i++) {
            Event e = list.get(i);
            if (e.tick() != now || e.pos().distanceToSqr(pos) > 4.0) {
                continue;
            }
            if (src == null) {
                src = e.source();
            }
            if (e.radius() >= radius) {
                return;
            }
            list.remove(i);
            break;
        }
        list.add(new Event(nextId++, pos, radius, sharp, src, now, sound, volume, pitch, category));
    }

    public static List<Event> recent(ServerLevel level, long now, long maxAge) {
        List<Event> list = EVENTS.get(level);
        if (list == null || list.isEmpty()) {
            return List.of();
        }
        List<Event> out = new ArrayList<>();
        for (Event e : list) {
            if (now - e.tick() <= maxAge) {
                out.add(e);
            }
        }
        return out;
    }

    public static boolean isGlass(BlockState s) {
        return s.is(Tags.Blocks.GLASS_BLOCKS) || s.is(Tags.Blocks.GLASS_PANES);
    }

    public static double materialRadius(BlockState s) {
        if (isGlass(s)) {
            return 31.0;
        }
        if (s.is(BlockTags.WOOL) || s.is(BlockTags.WOOL_CARPETS) || s.is(Blocks.MOSS_BLOCK) || s.is(Blocks.MOSS_CARPET)) {
            return 1.0;
        }
        if (s.is(BlockTags.LEAVES)) {
            return 4.0;
        }
        if (s.is(BlockTags.MINEABLE_WITH_PICKAXE)) {
            return 21.0;
        }
        if (s.is(BlockTags.MINEABLE_WITH_AXE)) {
            return 14.0;
        }
        if (s.is(BlockTags.MINEABLE_WITH_SHOVEL) || s.is(BlockTags.MINEABLE_WITH_HOE)) {
            return 8.0;
        }
        return 6.0;
    }

    public static double floorFactor(BlockState s) {
        if (s.is(BlockTags.WOOL) || s.is(BlockTags.WOOL_CARPETS) || s.is(Blocks.MOSS_BLOCK) || s.is(Blocks.MOSS_CARPET)) {
            return 0.1;
        }
        if (s.is(BlockTags.MINEABLE_WITH_PICKAXE)) {
            return 1.3;
        }
        if (s.is(BlockTags.MINEABLE_WITH_AXE)) {
            return 1.1;
        }
        if (s.is(BlockTags.MINEABLE_WITH_SHOVEL)) {
            return 0.8;
        }
        return 1.0;
    }
}
