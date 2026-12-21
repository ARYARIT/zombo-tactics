package com.example.zombietactics;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.example.zombietactics.learning.Evolution;
import com.example.zombietactics.learning.HordeMind;
import com.example.zombietactics.learning.Profile;
import com.example.zombietactics.learning.Skill;
import com.example.zombietactics.learning.Stacking;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

@EventBusSubscriber(modid = ZombieTactics.MODID)
public class HordeCommands {
    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("horde")
                .requires(src -> src.hasPermission(2))
                .then(Commands.literal("spawn")
                        .then(Commands.argument("count", IntegerArgumentType.integer(1, 300))
                                .executes(c -> spawn(c, IntegerArgumentType.getInteger(c, "count"))))
                        .executes(c -> spawn(c, 24)))
                .then(Commands.literal("clear").executes(HordeCommands::clear))
                .then(Commands.literal("natural")
                        .then(Commands.literal("on").executes(c -> natural(c, true)))
                        .then(Commands.literal("off").executes(c -> natural(c, false))))
                .then(Commands.literal("tactic")
                        .then(Commands.literal("auto").executes(c -> tactic(c, null)))
                        .then(Commands.literal("swarm").executes(c -> tactic(c, Tactic.SWARM)))
                        .then(Commands.literal("flank").executes(c -> tactic(c, Tactic.FLANK)))
                        .then(Commands.literal("encircle").executes(c -> tactic(c, Tactic.ENCIRCLE)))
                        .then(Commands.literal("ambush").executes(c -> tactic(c, Tactic.AMBUSH))))
                .then(Commands.literal("mind")
                        .then(Commands.literal("reset").executes(HordeCommands::mindReset))
                        .then(Commands.literal("skill")
                                .then(Commands.argument("name", StringArgumentType.word())
                                        .then(Commands.argument("percent", IntegerArgumentType.integer(0, 100))
                                                .executes(c -> mindSkill(c, StringArgumentType.getString(c, "name"),
                                                        IntegerArgumentType.getInteger(c, "percent"))))))
                        .executes(HordeCommands::mind))
                .then(Commands.literal("day")
                        .then(Commands.literal("real").executes(c -> day(c, -1)))
                        .then(Commands.argument("n", IntegerArgumentType.integer(0, 1000))
                                .executes(c -> day(c, IntegerArgumentType.getInteger(c, "n")))))
                .then(Commands.literal("evolution")
                        .then(Commands.literal("on").executes(c -> evolution(c, true)))
                        .then(Commands.literal("off").executes(c -> evolution(c, false))))
                .then(Commands.literal("voices")
                        .then(Commands.literal("on").executes(c -> voices(c, true)))
                        .then(Commands.literal("off").executes(c -> voices(c, false))))
                .then(Commands.literal("learning")
                        .then(Commands.literal("on").executes(c -> learning(c, true)))
                        .then(Commands.literal("off").executes(c -> learning(c, false))))
                .then(Commands.literal("debug")
                        .then(Commands.literal("on").executes(c -> debug(c, true)))
                        .then(Commands.literal("off").executes(c -> debug(c, false))))
                .then(Commands.literal("pause")
                        .then(Commands.literal("on").executes(c -> pause(c, true)))
                        .then(Commands.literal("off").executes(c -> pause(c, false))))
                .then(Commands.literal("sun")
                        .then(Commands.literal("on").executes(c -> sun(c, true)))
                        .then(Commands.literal("off").executes(c -> sun(c, false))))
                .then(Commands.literal("sounds")
                        .then(Commands.literal("on").executes(c -> sounds(c, true)))
                        .then(Commands.literal("off").executes(c -> sounds(c, false))))
                .then(Commands.literal("mobs")
                        .then(Commands.literal("block").executes(c -> mobs(c, true)))
                        .then(Commands.literal("allow").executes(c -> mobs(c, false))))
                .then(Commands.literal("apocalypse")
                        .then(Commands.literal("on").executes(c -> apocalypse(c, true)))
                        .then(Commands.literal("off").executes(c -> apocalypse(c, false)))
                        .then(Commands.literal("max")
                                .then(Commands.argument("count", IntegerArgumentType.integer(5, 300))
                                        .executes(c -> apocalypseMax(c, IntegerArgumentType.getInteger(c, "count"))))))
                .then(Commands.literal("variants")
                        .then(Commands.literal("night")
                                .then(Commands.literal("on").executes(c -> variantsNight(c, true)))
                                .then(Commands.literal("off").executes(c -> variantsNight(c, false))))
                        .then(Commands.argument("percent", IntegerArgumentType.integer(0, 100))
                                .executes(c -> variants(c, IntegerArgumentType.getInteger(c, "percent")))))
                .then(Commands.literal("vision")
                        .executes(HordeCommands::visionStatus))
                .then(Commands.literal("voice")
                        .then(Commands.literal("max")
                                .then(Commands.argument("blocks", DoubleArgumentType.doubleArg(5, 128))
                                        .executes(c -> voiceMax(c, DoubleArgumentType.getDouble(c, "blocks")))))
                        .executes(HordeCommands::voiceStatus))
                .then(Commands.literal("info").executes(HordeCommands::info))
                .then(Commands.literal("stats")
                        .then(Commands.literal("reset").executes(HordeCommands::statsReset))
                        .executes(HordeCommands::stats)));
    }

    private static void say(CommandContext<CommandSourceStack> c, String msg) {
        c.getSource().sendSuccess(() -> Component.literal(msg), false);
    }

    private static int spawn(CommandContext<CommandSourceStack> c, int count) throws CommandSyntaxException {
        ServerPlayer player = c.getSource().getPlayerOrException();
        int n = HordeSpawner.spawn(c.getSource().getLevel(), player, count);
        say(c, "Создано тактических зомби: " + n + " из " + count);
        return n;
    }

    private static int clear(CommandContext<CommandSourceStack> c) {
        int n = HordeSpawner.clear(c.getSource().getLevel());
        say(c, "Убрано зомби: " + n);
        return n;
    }

    private static int natural(CommandContext<CommandSourceStack> c, boolean on) {
        Settings.allowNatural = on;
        say(c, "Обычные зомби: " + (on ? "РАЗРЕШЕНЫ" : "ЗАБЛОКИРОВАНЫ (только /horde spawn)"));
        return 1;
    }

    private static int tactic(CommandContext<CommandSourceStack> c, Tactic t) {
        Settings.forcedTactic = t;
        say(c, "Тактика: " + (t == null ? "авто (по размеру отряда)" : t.label));
        return 1;
    }

    private static int debug(CommandContext<CommandSourceStack> c, boolean on) {
        Settings.debug = on;
        if (!on) {
            SquadDebugPayload empty = new SquadDebugPayload(java.util.List.of(), new float[6], java.util.List.of(),
                    java.util.List.of());
            for (ServerPlayer p : c.getSource().getServer().getPlayerList().getPlayers()) {
                net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, empty);
            }
        }
        say(c, "Отладка отрядов: " + (on ? "ВКЛ" : "ВЫКЛ"));
        return 1;
    }

    private static int pause(CommandContext<CommandSourceStack> c, boolean on) {
        Settings.paused = on;
        say(c, "Пауза ИИ зомби: " + (on ? "ВКЛ (они замерли)" : "ВЫКЛ"));
        return 1;
    }

    private static int sounds(CommandContext<CommandSourceStack> c, boolean on) {
        Settings.hearWorldSounds = on;
        say(c, "Зомби слышат звуки мира и других модов: " + (on ? "ВКЛ" : "ВЫКЛ"));
        return 1;
    }

    private static int variants(CommandContext<CommandSourceStack> c, int percent) {
        Settings.variantChance = percent / 100.0;
        say(c, "Доля особых зомби (лучники, подрывники, смертники, лазуны) среди новых: " + percent + "%");
        return 1;
    }

    private static int variantsNight(CommandContext<CommandSourceStack> c, boolean on) {
        Settings.variantsNightOnly = on;
        say(c, "Особые зомби появляются только ночью: " + (on ? "ВКЛ" : "ВЫКЛ (спавн и днём)"));
        return 1;
    }

    private static int mobs(CommandContext<CommandSourceStack> c, boolean block) {
        Settings.blockVanillaMobs = block;
        say(c, "Спавн криперов, скелетов и пауков: " + (block ? "ЗАБЛОКИРОВАН (яйца и /summon работают)" : "РАЗРЕШЁН"));
        return 1;
    }

    private static int apocalypse(CommandContext<CommandSourceStack> c, boolean on) {
        Settings.apocalypse = on;
        say(c, "Зомби-апокалипсис: " + (on ? "ВКЛ (группы тактических зомби возникают вокруг игроков)" : "ВЫКЛ"));
        return 1;
    }

    private static int apocalypseMax(CommandContext<CommandSourceStack> c, int n) {
        Settings.apocalypseMax = n;
        say(c, "Зомби апокалипсиса рядом с одним игроком: до " + n);
        return 1;
    }

    private static int sun(CommandContext<CommandSourceStack> c, boolean immune) {
        Settings.sunImmune = immune;
        say(c, "Тактические зомби " + (immune ? "не горят" : "горят") + " на солнце");
        return 1;
    }

    private static int visionStatus(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer player = c.getSource().getPlayerOrException();
        Perception.Zones z = Perception.zones(player, c.getSource().getLevel());
        say(c, "Зрение зомби всегда включено и считается по таблице. Сейчас для тебя (" + z.note() + "):");
        say(c, String.format("Центральное: %.0f бл., угол %.0f° | Основное: %.0f бл., угол %.0f° | Периферийное: %s, угол %.0f°",
                z.centralRange(), z.centralHalf() * 2, z.mainRange(), z.mainHalf() * 2,
                z.periphRange() > 0 ? String.format("%.0f бл.", z.periphRange()) : "не видят (ты стоишь)", z.periphHalf() * 2));
        return 1;
    }

    private static int voiceMax(CommandContext<CommandSourceStack> c, double blocks) {
        Settings.voiceMaxRange = blocks;
        say(c, "Дальность слуха для громкого крика: " + blocks + " блоков (шёпот x0.3)");
        return 1;
    }

    private static int voiceStatus(CommandContext<CommandSourceStack> c) {
        if (!VoiceHearing.available) {
            say(c, "Слух: НЕТ. Simple Voice Chat не найден, зомби не слышат игроков (мод опциональный).");
            return 0;
        }
        say(c, "Слух: ЕСТЬ (Simple Voice Chat подключён). Макс. дальность крика " + Settings.voiceMaxRange + " блоков.");
        int n = 0;
        for (ServerPlayer p : c.getSource().getLevel().players()) {
            VoiceHearing.Sample s = VoiceHearing.active(p.getUUID());
            if (s != null) {
                n++;
                say(c, p.getGameProfile().getName() + ": " + String.format("%.0f дБ, слышно на %.0f блоков%s", s.db(),
                        s.range(), s.whisper() ? " (шёпот)" : ""));
            }
        }
        if (n == 0) {
            say(c, "Сейчас никто не говорит. Скажи что-нибудь в микрофон и повтори команду.");
        }
        return n;
    }

    private static int info(CommandContext<CommandSourceStack> c) {
        ServerLevel level = c.getSource().getLevel();
        SquadManager m = SquadManager.of(level);
        if (m.squads.isEmpty()) {
            say(c, "Отрядов нет. Создай: /horde spawn 30");
            return 0;
        }
        long now = level.getGameTime();
        say(c, "Отрядов: " + m.squads.size() + ", зомби: " + m.agents.size());
        for (Squad s : m.squads) {
            String tgt = s.target != null ? s.target.getGameProfile().getName() : "нет цели";
            String contact = s.knownPlayer == null ? "игрока не знают"
                    : "видели " + ((now - s.lastVisualTick) / 20) + "с назад, контакт " + ((now - s.lastContactTick) / 20) + "с назад";
            say(c, "#" + s.id + " " + s.tactic.label + " | " + s.phase.label + " " + (s.phaseAge(now) / 20) + "с | n="
                    + s.members.size() + " | цель: " + tgt + " | " + contact + (s.note.isEmpty() ? "" : " | " + s.note));
        }
        return m.squads.size();
    }

    private static int mind(CommandContext<CommandSourceStack> c) {
        ServerLevel level = c.getSource().getLevel();
        int day = Evolution.day(level);
        double mat = Evolution.maturity(day);
        say(c, String.format("Орда: день %d%s | возраст %.0f%% | потолок навыков %.0f%% | эволюция %s, обучение %s", day,
                Evolution.dayOffset != 0 ? " (сдвиг " + Evolution.dayOffset + ")" : "", mat * 100,
                Evolution.skillCap(day) * 100, Settings.evolution ? "ВКЛ" : "ВЫКЛ", Settings.learning ? "ВКЛ" : "ВЫКЛ"));
        say(c, "Открыто: обычные зомби" + unlocked(day, Evolution.UNLOCK_CLIMBER, "скалолазы")
                + unlocked(day, Evolution.UNLOCK_ARCHER, "лучники") + unlocked(day, Evolution.UNLOCK_SUICIDE, "смертники")
                + unlocked(day, Evolution.UNLOCK_BOMBER, "подрывники"));
        say(c, "Пирамид из зомби строится сейчас: " + Stacking.of(level).jobCount());
        HordeMind m = HordeMind.get(level);
        if (m.profiles.isEmpty()) {
            say(c, "Орда пока никого не знает.");
            return 0;
        }
        for (Profile p : m.profiles.values()) {
            double iq = Evolution.iq(day, p);
            double scale = Evolution.hordeScale(day, p);
            say(c, String.format("== %s | ум %.0f%% | размер орды %.0f%% (до %d рядом) | налётов %d, убийств %d | опыт %.0f%%", p.name,
                    iq * 100, scale * 100, Math.max(6, (int) Math.round(Settings.apocalypseMax * scale)), p.raids, p.kills,
                    p.coordination * 100));
            StringBuilder sb = new StringBuilder("Навыки:");
            for (Skill sk : Skill.values()) {
                sb.append(String.format(" %s %.0f%%;", sk.label, p.skill(sk) * 100));
            }
            say(c, sb.toString());
            long exits = p.exits.stream().filter(e -> e.conf >= 0.25).count();
            say(c, "База: " + (p.base == null ? "неизвестна" : p.base.toShortString() + " (уверенность "
                    + Math.round(p.baseConf * 100) + "%)") + " | известных выходов: " + exits);
            for (java.util.Map.Entry<Tactic, double[]> e : p.tactics.entrySet()) {
                say(c, String.format("  %s: атак %.0f, ср. награда %.1f", e.getKey().label, e.getValue()[0],
                        e.getValue()[0] > 0 ? e.getValue()[1] / e.getValue()[0] : 0.0));
            }
            for (String l : p.lessons) {
                say(c, "  · " + l);
            }
        }
        return m.profiles.size();
    }

    private static String unlocked(int day, int unlockDay, String name) {
        return day >= unlockDay ? ", " + name + " (" + Math.round(Evolution.unlockRamp(day, unlockDay) * 100) + "%)" : "";
    }

    private static int mindReset(CommandContext<CommandSourceStack> c) {
        HordeMind.resetAll(c.getSource().getLevel());
        say(c, "Память орды стёрта: орда ничего не знает об игроках.");
        return 1;
    }

    private static int mindSkill(CommandContext<CommandSourceStack> c, String name, int percent) throws CommandSyntaxException {
        Skill sk = Skill.byName(name);
        if (sk == null) {
            say(c, "Навык не найден. Есть: tower, barricade, moat, lure, cover_fire, backdoor");
            return 0;
        }
        ServerPlayer player = c.getSource().getPlayerOrException();
        ServerLevel level = c.getSource().getLevel();
        Profile p = HordeMind.profile(level, player);
        p.skill[sk.ordinal()] = percent / 100.0;
        HordeMind.get(level).setDirty();
        say(c, "Навык орды против тебя: " + sk.label + " = " + percent + "% (потолок по дню " + Math.round(
                Evolution.skillCap(Evolution.day(level)) * 100) + "%: выше он сам не вырастет)");
        return 1;
    }

    private static int day(CommandContext<CommandSourceStack> c, int n) {
        ServerLevel level = c.getSource().getLevel();
        Evolution.dayOffset = n < 0 ? 0 : n - Evolution.traits(level).warp(Evolution.realDay(level));
        say(c, "День орды: " + Evolution.day(level) + (n < 0 ? " (настоящий)" : " (сдвинут для проверки)"));
        return 1;
    }

    private static int evolution(CommandContext<CommandSourceStack> c, boolean on) {
        Settings.evolution = on;
        say(c, "Взросление орды по дням: " + (on ? "ВКЛ (сначала мало и глупо, потом больше и умнее)" : "ВЫКЛ (орда сразу взрослая)"));
        return 1;
    }

    private static int voices(CommandContext<CommandSourceStack> c, boolean on) {
        Settings.voices = on;
        say(c, "Свои голоса зомби: " + (on ? "ВКЛ (ванильный рык заглушён)" : "ВЫКЛ (ванильные звуки)"));
        return 1;
    }

    private static int learning(CommandContext<CommandSourceStack> c, boolean on) {
        Settings.learning = on;
        say(c, "Обучение хитростям игрока: " + (on ? "ВКЛ" : "ВЫКЛ"));
        return 1;
    }

    private static int stats(CommandContext<CommandSourceStack> c) {
        say(c, "Итоги атак (эпизод = одна атака отряда). Награда = урон + 20 за убийство - потери:");
        for (Tactic t : Tactic.values()) {
            TacticStats.Entry e = TacticStats.GLOBAL.get(t);
            if (e.episodes == 0) {
                say(c, t.label + ": данных нет");
                continue;
            }
            say(c, String.format("%s: атак %d | убийств игрока %d | отряд уничтожен %d | отступил %d | потерял цель %d"
                            + " | ср. урон %.1f | ср. потери %.1f | ср. награда %.1f | ср. время %.0fс",
                    t.label, e.episodes, e.playerKills, e.wipes, e.retreats, e.lost,
                    e.damage / e.episodes, e.losses / e.episodes, e.reward / e.episodes, e.seconds / e.episodes));
        }
        return 1;
    }

    private static int statsReset(CommandContext<CommandSourceStack> c) {
        TacticStats.GLOBAL.reset();
        say(c, "Статистика сброшена");
        return 1;
    }
}
