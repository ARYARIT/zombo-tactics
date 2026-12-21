package com.example.zombietactics.learning;

import com.example.zombietactics.Settings;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerLevel;

public final class Evolution {
    public static int UNLOCK_CLIMBER = 4;
    public static int UNLOCK_ARCHER = 8;
    public static int UNLOCK_SUICIDE = 14;
    public static int UNLOCK_BOMBER = 20;
    private static final double RAMP_DAYS = 12.0;

    public static int dayOffset = 0;

    @Nullable
    static Traits traits;

    private Evolution() {}

    public static Traits traits(ServerLevel level) {
        traits = HordeMind.get(level).traits();
        return traits;
    }

    public static void reset() {
        traits = null;
        dayOffset = 0;
    }

    public static int realDay(ServerLevel level) {
        return (int) (level.getServer().overworld().getDayTime() / 24000L);
    }

    public static int day(ServerLevel level) {
        if (!Settings.evolution) {
            return 1000;
        }
        return Math.max(0, traits(level).warp(realDay(level)) + dayOffset);
    }

    public static double maturity(int day) {
        return 1.0 - Math.exp(-day / 22.0);
    }

    public static double skillCap(int day) {
        return Math.min(1.0, 0.10 + day / 45.0);
    }

    public static double iq(int day, @Nullable Profile p) {
        double coord = p == null ? 0.0 : p.coordination;
        return clamp(0.80 * maturity(day) + 0.20 * coord);
    }

    public static double hordeScale(int day, @Nullable Profile p) {
        double raids = p == null ? 0.0 : p.raids / 80.0;
        return Math.min(1.0, Math.max(0.18, 0.18 + 0.82 * maturity(day) + raids));
    }

    public static double unlockRamp(int day, int unlockDay) {
        double start = traits == null ? unlockDay : unlockDay * traits.unlockFactor(unlockDay);
        return clamp((day - start) / RAMP_DAYS);
    }

    private static double clamp(double v) {
        return Math.max(0.0, Math.min(1.0, v));
    }
}
