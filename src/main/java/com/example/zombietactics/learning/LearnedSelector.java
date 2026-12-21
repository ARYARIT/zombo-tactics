package com.example.zombietactics.learning;

import com.example.zombietactics.Settings;
import com.example.zombietactics.Squad;
import com.example.zombietactics.Tactic;
import com.example.zombietactics.TacticSelector;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;

public final class LearnedSelector implements TacticSelector {
    public static final LearnedSelector INSTANCE = new LearnedSelector();

    private LearnedSelector() {}

    @Override
    public Tactic choose(Squad squad, Player target, ServerLevel level) {
        if (Settings.forcedTactic != null) {
            return Settings.forcedTactic;
        }
        int n = squad.members.size();
        double iq = squad.iq;
        Profile p = squad.profile(level);
        double cover = p == null ? 0.0 : p.skill(Skill.COVER_FIRE);
        double back = p == null ? 0.0 : p.skill(Skill.BACKDOOR);

        Map<Tactic, Double> w = new EnumMap<>(Tactic.class);
        w.put(Tactic.SWARM, 1.5 - 1.0 * iq + (n <= 3 ? 0.9 : 0.0));
        if (iq >= 0.2 && n >= 3) {
            w.put(Tactic.FLANK, 0.4 + 1.1 * iq);
        }
        if (iq >= 0.45 && n >= 6) {
            w.put(Tactic.ENCIRCLE, 0.3 + 0.9 * iq * Math.min(1.0, n / 12.0));
        }
        if (p != null && iq >= 0.4 && n >= 4 && back > 0.15 && Learning.hasAmbushExits(p)
                && p.base != null && target.position().distanceToSqr(p.base.getX(), p.base.getY(), p.base.getZ()) < 30.0 * 30.0) {
            w.put(Tactic.AMBUSH, 0.4 + 2.2 * back);
        }

        boolean high = target.getY() - squad.centroid.y >= 3.0;
        for (Map.Entry<Tactic, Double> e : w.entrySet()) {
            Tactic t = e.getKey();
            double v = e.getValue();
            if (p != null) {
                double[] st = p.tactics.get(t);
                if (st != null && st[0] >= 2.0) {
                    double avg = st[1] / st[0];
                    v *= Math.exp(Math.max(-1.0, Math.min(1.0, avg / 20.0)) * 0.9 * iq);
                }
            }
            if (t == Tactic.SWARM) {
                v *= 1.0 - 0.7 * cover;
                if (high) {
                    v *= 0.6;
                }
            } else {
                v *= 1.0 + 0.6 * cover;
                if (high && t == Tactic.ENCIRCLE) {
                    v *= 1.4;
                }
            }
            if (p != null && p.lastTactic == t && iq > 0.3) {
                v *= 0.55;
            }
            e.setValue(Math.max(0.01, v));
        }
        double sum = 0.0;
        for (double v : w.values()) {
            sum += v;
        }
        double r = level.random.nextDouble() * sum;
        Tactic pick = Tactic.SWARM;
        for (Map.Entry<Tactic, Double> e : w.entrySet()) {
            r -= e.getValue();
            pick = e.getKey();
            if (r < 0.0) {
                break;
            }
        }
        return pick;
    }
}
