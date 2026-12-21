package com.example.zombietactics;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;

public interface TacticSelector {
    Tactic choose(Squad squad, Player target, ServerLevel level);

    TacticSelector RULES = (squad, target, level) -> {
        if (Settings.forcedTactic != null) {
            return Settings.forcedTactic;
        }
        int n = squad.members.size();
        if (n <= 3) {
            return Tactic.SWARM;
        }
        if (n <= 7) {
            return Tactic.FLANK;
        }
        return level.random.nextBoolean() ? Tactic.FLANK : Tactic.ENCIRCLE;
    };
}
