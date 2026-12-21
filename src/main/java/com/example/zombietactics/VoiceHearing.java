package com.example.zombietactics;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nullable;

public final class VoiceHearing {
    public static volatile boolean available = false;

    public record Sample(double range, double db, boolean whisper, long nanos) {}

    private static final Map<UUID, Sample> ACTIVE = new ConcurrentHashMap<>();
    private static final long HOLD_NANOS = 600_000_000L;

    private VoiceHearing() {}

    public static double rangeForDb(double db, boolean whisper) {
        if (db < Settings.VOICE_FLOOR_DB) {
            return 0.0;
        }
        double norm = Math.min(1.0, Math.max(0.0,
                (db - Settings.VOICE_FLOOR_DB) / (Settings.VOICE_LOUD_DB - Settings.VOICE_FLOOR_DB)));
        double range = Settings.VOICE_MIN_RANGE + (Settings.voiceMaxRange - Settings.VOICE_MIN_RANGE) * norm;
        return whisper ? range * 0.3 : range;
    }

    public static void report(UUID player, short[] pcm, boolean whispering) {
        if (pcm == null || pcm.length == 0) {
            return;
        }
        double sum = 0.0;
        for (short v : pcm) {
            sum += (double) v * v;
        }
        double rms = Math.sqrt(sum / pcm.length) / 32768.0;
        double db = 20.0 * Math.log10(Math.max(rms, 1e-6));
        if (db < Settings.VOICE_FLOOR_DB) {
            return;
        }
        double range = rangeForDb(db, whispering);
        long now = System.nanoTime();
        Sample prev = ACTIVE.get(player);
        if (prev != null && now - prev.nanos() < HOLD_NANOS) {
            range = Math.max(range, prev.range() * 0.92);
        }
        ACTIVE.put(player, new Sample(range, db, whispering, now));
    }

    @Nullable
    public static Sample active(UUID player) {
        Sample s = ACTIVE.get(player);
        if (s == null) {
            return null;
        }
        if (System.nanoTime() - s.nanos() > HOLD_NANOS) {
            ACTIVE.remove(player, s);
            return null;
        }
        return s;
    }
}
