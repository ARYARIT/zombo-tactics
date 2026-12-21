package com.example.zombietactics;

import javax.annotation.Nullable;

public final class Settings {
    public static boolean debug = false;
    public static boolean allowNatural = false;
    @Nullable
    public static Tactic forcedTactic = null;
    public static boolean paused = false;
    public static boolean sunImmune = true;

    public static boolean evolution = true;
    public static boolean learning = true;

    public static boolean voices = true;

    public static final boolean realVision = true;
    public static final double PERIPHERAL_RANGE = 2.5;
    public static final double SIGHT_BOOST = 1.1;
    public static final double HEARING_BOOST = 1.15;
    public static final double ALERT_BOOST = 1.15;
    public static final double LOW_SIGHT_RANGE = 16.0;
    public static int MEMORY_TICKS = 300;
    public static int SEARCH_MEMORY_TICKS = 700;
    public static final int LOST_SIGHT_TICKS = 50;

    public static boolean hearWorldSounds = true;

    public static final boolean caveEcho = true;
    public static boolean blockVanillaMobs = true;
    public static boolean apocalypse = true;
    public static double DAY_SPAWN_CHANCE = 0.06;
    public static double DAY_CAP_SHARE = 0.2;
    public static int apocalypseMax = 80;
    public static int APOCALYPSE_GLOBAL_MAX = 400;
    public static boolean hordeDrift = true;
    public static double variantChance = 0.425;
    public static double modWeaponChance = 0.30;
    public static boolean variantsNightOnly = true;
    public static double archerSidearmChance = 0.30;

    public static double armorChance = 0.35;
    public static double armorPieceChance = 0.60;
    public static double retreatChance = 0.60;
    public static boolean scavenge = true;
    public static double scavengeRange = 10.0;

    public static double voiceMaxRange = 40.0;
    public static final double VOICE_MIN_RANGE = 4.0;
    public static final double VOICE_FLOOR_DB = -48.0;
    public static final double VOICE_LOUD_DB = -12.0;

    public static int MAX_SQUAD_SIZE = 14;
    public static double ENGAGE_RANGE = 56.0;
    public static int MIN_ASSAULT_SIZE = 3;

    public static double otherMonsterChance = 0.10;
    public static int otherMonsterCap = 4;
    public static int witchCap = 1;

    public static double developmentSpeed = 1.0;
    public static double learningSpeed = 1.0;
    public static double worldVariety = 1.0;
    public static boolean dodge = true;
    public static boolean boatEscape = true;
    public static boolean breakBoats = true;
    public static double boatMaturity = 0.45;
    public static boolean cutWebs = true;
    public static double shearsChance = 0.20;
    public static boolean drowning = true;
    public static boolean climberLeaps = true;
    public static double leapMin = 3.0;
    public static double leapMax = 8.0;
    public static double suicideBlast = 3.2;

    private Settings() {}
}
