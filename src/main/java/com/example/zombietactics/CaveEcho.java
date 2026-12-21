package com.example.zombietactics;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

@EventBusSubscriber(modid = ZombieTactics.MODID)
public final class CaveEcho {
    private record Pending(long due, Vec3 pos, SoundEvent sound, SoundSource category, float volume, float pitch) {}

    private static final Map<ServerLevel, List<Pending>> QUEUE = new IdentityHashMap<>();
    private static final int MAX_PENDING = 48;
    private static final int MAX_PER_TICK = 4;
    private static long budgetTick = -1;
    private static int budget;

    
    public static boolean playing;

    private CaveEcho() {}

    public static void clear() {
        QUEUE.clear();
    }

    
    public static void consider(ServerLevel level, SoundEvent sound, SoundSource category, Vec3 pos, float volume,
                                float pitch) {
        if (playing || !Settings.caveEcho || volume < 0.4F || category == SoundSource.MUSIC
                || category == SoundSource.RECORDS || category == SoundSource.WEATHER
                || category == SoundSource.AMBIENT || category == SoundSource.MASTER) {
            return;
        }
        long now = level.getGameTime();
        if (budgetTick != now) {
            budgetTick = now;
            budget = MAX_PER_TICK;
        }
        if (budget <= 0) {
            return;
        }
        List<Pending> list = QUEUE.computeIfAbsent(level, k -> new ArrayList<>());
        if (list.size() >= MAX_PENDING) {
            return;
        }
        Acoustics.Reverb r = Acoustics.reverb(level, pos);
        if (r.factor() <= 0.05) {
            return;
        }
        budget--;
        long delay = Math.max(3L, Math.min(16L, Math.round(r.size() * 0.6)));
        float vol = (float) Math.min(1.0, volume) * 0.5F * (float) (0.5 + 0.5 * r.factor());
        list.add(new Pending(now + delay, offset(level, pos, r.size()), sound, category, vol, pitch * 0.93F));
        if (r.factor() > 0.8 && r.size() > 5.0) {
            list.add(new Pending(now + delay * 2, offset(level, pos, r.size()), sound, category, vol * 0.5F,
                    pitch * 0.86F));
        }
    }

    
    private static Vec3 offset(ServerLevel level, Vec3 pos, double size) {
        double spread = Math.min(4.0, size * 0.4);
        return pos.add((level.random.nextDouble() - 0.5) * 2.0 * spread, 0.0, (level.random.nextDouble() - 0.5) * 2.0 * spread);
    }

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        List<Pending> list = QUEUE.get(level);
        if (list == null || list.isEmpty()) {
            return;
        }
        long now = level.getGameTime();
        List<Pending> due = new ArrayList<>();
        list.removeIf(p -> {
            if (p.due() <= now) {
                due.add(p);
                return true;
            }
            return false;
        });
        for (Pending p : due) {
            playing = true;
            try {
                level.playSound(null, p.pos().x, p.pos().y, p.pos().z, p.sound(), p.category(), p.volume(), p.pitch());
            } finally {
                playing = false;
            }
        }
    }
}
