package com.example.zombietactics;

import java.util.ArrayList;
import java.util.List;
import net.neoforged.neoforge.common.ModConfigSpec;

public final class Config {
    private static final ModConfigSpec.Builder B = new ModConfigSpec.Builder();
    private static final List<Runnable> APPLY = new ArrayList<>();
    public static final ModConfigSpec SPEC;

    static {
        B.push("horde");
        {
            var v = B.comment("Постоянный спавн орды вокруг игроков").define("apocalypse", Settings.apocalypse);
            APPLY.add(() -> Settings.apocalypse = v.get());
        }
        {
            var v = B.comment("Зомби рядом с одним игроком").defineInRange("maxNearPlayer", Settings.apocalypseMax, 0, 400);
            APPLY.add(() -> Settings.apocalypseMax = v.get());
        }
        {
            var v = B.comment("Зомби во всём мире").defineInRange("maxTotal", Settings.APOCALYPSE_GLOBAL_MAX, 0, 2000);
            APPLY.add(() -> Settings.APOCALYPSE_GLOBAL_MAX = v.get());
        }
        {
            var v = B.comment("Шанс группы днём (проверка раз в 2 с)").defineInRange("daySpawnChance", Settings.DAY_SPAWN_CHANCE, 0.0, 1.0);
            APPLY.add(() -> Settings.DAY_SPAWN_CHANCE = v.get());
        }
        {
            var v = B.comment("Доля ночного лимита днём").defineInRange("dayCapShare", Settings.DAY_CAP_SHARE, 0.0, 1.0);
            APPLY.add(() -> Settings.DAY_CAP_SHARE = v.get());
        }
        {
            var v = B.comment("Патрули дрейфуют к игроку").define("drift", Settings.hordeDrift);
            APPLY.add(() -> Settings.hordeDrift = v.get());
        }
        {
            var v = B.comment("Разрешить ванильных зомби").define("allowVanillaZombies", Settings.allowNatural);
            APPLY.add(() -> Settings.allowNatural = v.get());
        }
        {
            var v = B.comment("Не горят на солнце").define("sunImmune", Settings.sunImmune);
            APPLY.add(() -> Settings.sunImmune = v.get());
        }
        B.pop();
        B.push("variants");
        {
            var v = B.comment("Общая доля особых зомби").defineInRange("specialShare", Settings.variantChance, 0.0, 1.0);
            APPLY.add(() -> Settings.variantChance = v.get());
        }
        {
            var v = B.comment("Особые только ночью и в грозу").define("nightOnly", Settings.variantsNightOnly);
            APPLY.add(() -> Settings.variantsNightOnly = v.get());
        }
        {
            var v = B.comment("Вес лучников среди особых").defineInRange("archerWeight", com.example.zombietactics.variant.ModEntities.W_ARCHER, 0.0, 100.0);
            APPLY.add(() -> com.example.zombietactics.variant.ModEntities.W_ARCHER = v.get());
        }
        {
            var v = B.comment("Вес скалолазов").defineInRange("climberWeight", com.example.zombietactics.variant.ModEntities.W_CLIMBER, 0.0, 100.0);
            APPLY.add(() -> com.example.zombietactics.variant.ModEntities.W_CLIMBER = v.get());
        }
        {
            var v = B.comment("Вес смертников").defineInRange("suicideWeight", com.example.zombietactics.variant.ModEntities.W_SUICIDE, 0.0, 100.0);
            APPLY.add(() -> com.example.zombietactics.variant.ModEntities.W_SUICIDE = v.get());
        }
        {
            var v = B.comment("Вес подрывников").defineInRange("bomberWeight", com.example.zombietactics.variant.ModEntities.W_BOMBER, 0.0, 100.0);
            APPLY.add(() -> com.example.zombietactics.variant.ModEntities.W_BOMBER = v.get());
        }
        {
            var v = B.comment("День появления скалолазов").defineInRange("climberDay", com.example.zombietactics.learning.Evolution.UNLOCK_CLIMBER, 0, 1000);
            APPLY.add(() -> com.example.zombietactics.learning.Evolution.UNLOCK_CLIMBER = v.get());
        }
        {
            var v = B.comment("День появления лучников").defineInRange("archerDay", com.example.zombietactics.learning.Evolution.UNLOCK_ARCHER, 0, 1000);
            APPLY.add(() -> com.example.zombietactics.learning.Evolution.UNLOCK_ARCHER = v.get());
        }
        {
            var v = B.comment("День появления смертников").defineInRange("suicideDay", com.example.zombietactics.learning.Evolution.UNLOCK_SUICIDE, 0, 1000);
            APPLY.add(() -> com.example.zombietactics.learning.Evolution.UNLOCK_SUICIDE = v.get());
        }
        {
            var v = B.comment("День появления подрывников").defineInRange("bomberDay", com.example.zombietactics.learning.Evolution.UNLOCK_BOMBER, 0, 1000);
            APPLY.add(() -> com.example.zombietactics.learning.Evolution.UNLOCK_BOMBER = v.get());
        }
        B.pop();
        B.push("evolution");
        {
            var v = B.comment("Орда взрослеет по дням (false = сразу взрослая)").define("evolution", Settings.evolution);
            APPLY.add(() -> Settings.evolution = v.get());
        }
        {
            var v = B.comment("Орда учится на действиях игрока").define("learning", Settings.learning);
            APPLY.add(() -> Settings.learning = v.get());
        }
        {
            var v = B.comment("Общая скорость взросления").defineInRange("developmentSpeed", Settings.developmentSpeed, 0.1, 10.0);
            APPLY.add(() -> Settings.developmentSpeed = v.get());
        }
        {
            var v = B.comment("Общая скорость изучения навыков").defineInRange("learningSpeed", Settings.learningSpeed, 0.0, 10.0);
            APPLY.add(() -> Settings.learningSpeed = v.get());
        }
        {
            var v = B.comment("Различия между мирами: 0 = все одинаковые, 1 = максимум").defineInRange("worldVariety", Settings.worldVariety, 0.0, 1.0);
            APPLY.add(() -> Settings.worldVariety = v.get());
        }
        B.pop();
        B.push("abilities");
        {
            var v = B.comment("Уходят от своих взрывов и стрел").define("dodge", Settings.dodge);
            APPLY.add(() -> Settings.dodge = v.get());
        }
        {
            var v = B.comment("Вылезают из лодок и вагонеток").define("boatEscape", Settings.boatEscape);
            APPLY.add(() -> Settings.boatEscape = v.get());
        }
        {
            var v = B.comment("Развитая орда ломает лодки").define("breakBoats", Settings.breakBoats);
            APPLY.add(() -> Settings.breakBoats = v.get());
        }
        {
            var v = B.comment("Зрелость, с которой ломают лодки (0.45 ~ 13-й день)").defineInRange("boatMaturity", Settings.boatMaturity, 0.0, 1.0);
            APPLY.add(() -> Settings.boatMaturity = v.get());
        }
        {
            var v = B.comment("Срезают паутину ножницами и мечом").define("cutWebs", Settings.cutWebs);
            APPLY.add(() -> Settings.cutWebs = v.get());
        }
        {
            var v = B.comment("Шанс ножниц у нового зомби").defineInRange("shearsChance", Settings.shearsChance, 0.0, 1.0);
            APPLY.add(() -> Settings.shearsChance = v.get());
        }
        {
            var v = B.comment("Тонут как игрок и не превращаются в утопленников").define("drowning", Settings.drowning);
            APPLY.add(() -> Settings.drowning = v.get());
        }
        {
            var v = B.comment("Скалолазы прыгают").define("climberLeaps", Settings.climberLeaps);
            APPLY.add(() -> Settings.climberLeaps = v.get());
        }
        {
            var v = B.comment("Дальность прыжка неопытного").defineInRange("leapMin", Settings.leapMin, 2.0, 16.0);
            APPLY.add(() -> Settings.leapMin = v.get());
        }
        {
            var v = B.comment("Дальность прыжка опытного").defineInRange("leapMax", Settings.leapMax, 2.0, 16.0);
            APPLY.add(() -> Settings.leapMax = v.get());
        }
        {
            var v = B.comment("Сила взрыва смертника").defineInRange("suicideBlast", Settings.suicideBlast, 0.0, 10.0);
            APPLY.add(() -> Settings.suicideBlast = v.get());
        }
        B.pop();
        B.push("gear");
        {
            var v = B.comment("Подбирают вещи").define("scavenge", Settings.scavenge);
            APPLY.add(() -> Settings.scavenge = v.get());
        }
        {
            var v = B.comment("Радиус поиска вещей").defineInRange("scavengeRange", Settings.scavengeRange, 1.0, 48.0);
            APPLY.add(() -> Settings.scavengeRange = v.get());
        }
        {
            var v = B.comment("Шанс брони").defineInRange("armorChance", Settings.armorChance, 0.0, 1.0);
            APPLY.add(() -> Settings.armorChance = v.get());
        }
        {
            var v = B.comment("Шанс каждой детали брони").defineInRange("armorPieceChance", Settings.armorPieceChance, 0.0, 1.0);
            APPLY.add(() -> Settings.armorPieceChance = v.get());
        }
        {
            var v = B.comment("Шанс оружия из модов").defineInRange("modWeaponChance", Settings.modWeaponChance, 0.0, 1.0);
            APPLY.add(() -> Settings.modWeaponChance = v.get());
        }
        {
            var v = B.comment("Шанс запасного оружия у лучника").defineInRange("archerSidearmChance", Settings.archerSidearmChance, 0.0, 1.0);
            APPLY.add(() -> Settings.archerSidearmChance = v.get());
        }
        {
            var v = B.comment("Шанс отступить без боеприпасов").defineInRange("retreatChance", Settings.retreatChance, 0.0, 1.0);
            APPLY.add(() -> Settings.retreatChance = v.get());
        }
        B.pop();
        B.push("senses_and_squads");
        {
            var v = B.comment("Слышат звуки мира").define("hearWorldSounds", Settings.hearWorldSounds);
            APPLY.add(() -> Settings.hearWorldSounds = v.get());
        }
        {
            var v = B.comment("Свои голоса зомби").define("zombieVoices", Settings.voices);
            APPLY.add(() -> Settings.voices = v.get());
        }
        {
            var v = B.comment("Дальность слуха на крик (Simple Voice Chat)").defineInRange("voiceHearingRange", Settings.voiceMaxRange, 4.0, 128.0);
            APPLY.add(() -> Settings.voiceMaxRange = v.get());
        }
        {
            var v = B.comment("С какой дистанции отряд нападает").defineInRange("engageRange", Settings.ENGAGE_RANGE, 8.0, 128.0);
            APPLY.add(() -> Settings.ENGAGE_RANGE = v.get());
        }
        {
            var v = B.comment("Максимум зомби в отряде").defineInRange("maxSquadSize", Settings.MAX_SQUAD_SIZE, 1, 64);
            APPLY.add(() -> Settings.MAX_SQUAD_SIZE = v.get());
        }
        {
            var v = B.comment("Минимум для нападения").defineInRange("minAssaultSize", Settings.MIN_ASSAULT_SIZE, 1, 64);
            APPLY.add(() -> Settings.MIN_ASSAULT_SIZE = v.get());
        }
        {
            var v = B.comment("Память об игроке, тики (20 = 1 с)").defineInRange("memoryTicks", Settings.MEMORY_TICKS, 20, 12000);
            APPLY.add(() -> Settings.MEMORY_TICKS = v.get());
        }
        {
            var v = B.comment("Память в режиме поиска, тики").defineInRange("searchMemoryTicks", Settings.SEARCH_MEMORY_TICKS, 20, 12000);
            APPLY.add(() -> Settings.SEARCH_MEMORY_TICKS = v.get());
        }
        B.pop();
        B.push("other_mobs");
        {
            var v = B.comment("Убрать скелетов, пауков и криперов").define("blockSkeletonsSpidersCreepers", Settings.blockVanillaMobs);
            APPLY.add(() -> Settings.blockVanillaMobs = v.get());
        }
        {
            var v = B.comment("Доля естественных спавнов прочих монстров").defineInRange("spawnChance", Settings.otherMonsterChance, 0.0, 1.0);
            APPLY.add(() -> Settings.otherMonsterChance = v.get());
        }
        {
            var v = B.comment("Потолок каждого вида на игрока").defineInRange("capPerPlayer", Settings.otherMonsterCap, 0, 200);
            APPLY.add(() -> Settings.otherMonsterCap = v.get());
        }
        {
            var v = B.comment("Потолок ведьм на игрока").defineInRange("witchCapPerPlayer", Settings.witchCap, 0, 200);
            APPLY.add(() -> Settings.witchCap = v.get());
        }
        B.pop();
        SPEC = B.build();
    }

    private Config() {}

    public static void apply() {
        if (SPEC.isLoaded()) {
            APPLY.forEach(Runnable::run);
        }
    }
}
