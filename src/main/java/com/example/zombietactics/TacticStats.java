package com.example.zombietactics;

import java.util.EnumMap;
import java.util.Map;

public final class TacticStats {
    public enum Outcome {
        PLAYER_KILLED("игрок убит"), SQUAD_WIPED("отряд уничтожен"), RETREATED("отступил"), TARGET_LOST("цель потеряна");

        public final String label;

        Outcome(String label) {
            this.label = label;
        }
    }

    public static final class Entry {
        public int episodes;
        public int playerKills;
        public int wipes;
        public int retreats;
        public int lost;
        public double damage;
        public double losses;
        public double reward;
        public double seconds;
    }

    public static final TacticStats GLOBAL = new TacticStats();

    private final Map<Tactic, Entry> map = new EnumMap<>(Tactic.class);

    private TacticStats() {
        for (Tactic t : Tactic.values()) {
            map.put(t, new Entry());
        }
    }

    public Entry get(Tactic t) {
        return map.get(t);
    }

    public static double reward(double damage, int losses, Outcome outcome) {
        return damage + (outcome == Outcome.PLAYER_KILLED ? 20.0 : 0.0) - 1.0 * losses;
    }

    public synchronized double record(Tactic t, Outcome outcome, double damage, int losses, long ticks) {
        Entry e = map.get(t);
        e.episodes++;
        switch (outcome) {
            case PLAYER_KILLED -> e.playerKills++;
            case SQUAD_WIPED -> e.wipes++;
            case RETREATED -> e.retreats++;
            case TARGET_LOST -> e.lost++;
        }
        double r = reward(damage, losses, outcome);
        e.damage += damage;
        e.losses += losses;
        e.reward += r;
        e.seconds += ticks / 20.0;
        return r;
    }

    public synchronized void reset() {
        for (Entry e : map.values()) {
            e.episodes = 0;
            e.playerKills = 0;
            e.wipes = 0;
            e.retreats = 0;
            e.lost = 0;
            e.damage = 0;
            e.losses = 0;
            e.reward = 0;
            e.seconds = 0;
        }
    }
}
