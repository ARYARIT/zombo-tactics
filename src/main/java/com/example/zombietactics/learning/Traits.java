package com.example.zombietactics.learning;

import java.util.SplittableRandom;

public final class Traits {
    private static final int STAGE = 6;

    public final long seed;
    private final double pace;
    private final double boatFactor;
    private final double shearsFactor;

    public Traits(long seed) {
        this.seed = seed;
        SplittableRandom r = random(0);
        pace = range(r, 0.7, 1.35);
        boatFactor = range(r, 0.65, 1.35);
        shearsFactor = range(r, 0.4, 1.6);
    }

    public double boatMaturity() {
        return com.example.zombietactics.Settings.boatMaturity * boatFactor;
    }

    public double shearsChance() {
        return com.example.zombietactics.Settings.shearsChance * shearsFactor;
    }

    private SplittableRandom random(long salt) {
        return new SplittableRandom(seed ^ (salt * 0x9E3779B97F4A7C15L));
    }

    private static double range(SplittableRandom r, double min, double max) {
        double v = min + r.nextDouble() * (max - min);
        double middle = (min + max) / 2.0;
        return middle + (v - middle) * com.example.zombietactics.Settings.worldVariety;
    }

    public int warp(int realDay) {
        double age = 0.0;
        for (int i = 0; i * STAGE < realDay; i++) {
            age += Math.min(STAGE, realDay - i * STAGE) * pace * range(random(1000 + i), 0.35, 1.9);
        }
        return (int) (age * com.example.zombietactics.Settings.developmentSpeed);
    }

    public double unlockFactor(int unlockDay) {
        return range(random(100 + unlockDay), 0.5, 1.6);
    }

    public double learnRate(Skill s) {
        return range(random(200 + s.ordinal()), 0.4, 1.9);
    }

    public double learnDelay(Skill s) {
        return range(random(300 + s.ordinal()), 0.6, 1.6);
    }
}
