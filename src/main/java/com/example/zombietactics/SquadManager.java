package com.example.zombietactics;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.neoforged.neoforge.network.PacketDistributor;

public final class SquadManager {
    private static final Map<ServerLevel, SquadManager> MANAGERS = new IdentityHashMap<>();

    public static SquadManager of(ServerLevel level) {
        return MANAGERS.computeIfAbsent(level, SquadManager::new);
    }

    public static void clearAll() {
        MANAGERS.clear();
    }

    public final ServerLevel level;
    public final Map<UUID, ZombieAgent> agents = new HashMap<>();
    public final List<Squad> squads = new ArrayList<>();
    private int nextId = 1;
    private final Set<Zombie> pending = new LinkedHashSet<>();

    private SquadManager(ServerLevel level) {
        this.level = level;
    }

    public void tick() {
        long now = level.getGameTime();
        com.example.zombietactics.learning.HordeMind.tick(level, now);
        if (now % 10 == 0) {
            assign();
            applyPause();
        }
        if (Settings.debug && now % 5 == 2) {
            sendDebug();
        }
        if (Settings.paused) {
            return;
        }
        if (now % 5 == 0) {
            Iterator<Squad> it = squads.iterator();
            while (it.hasNext()) {
                Squad s = it.next();
                s.update(level, now, com.example.zombietactics.learning.LearnedSelector.INSTANCE);
                if (s.members.isEmpty()) {
                    it.remove();
                }
            }
        }
        for (Squad s : squads) {
            s.stepFlankSearch();
        }
        if (now % 20 == 7) {
            merge(now);
        }
        com.example.zombietactics.learning.Stacking.of(level).tick(this, now);
        com.example.zombietactics.sound.ZombieVoice.tick(level, this, now);
    }

    @javax.annotation.Nullable
    public static ZombieAgent agentOf(Zombie z) {
        if (!(z.level() instanceof ServerLevel sl)) {
            return null;
        }
        return of(sl).agents.get(z.getUUID());
    }

    private void assign() {
        agents.values().removeIf(a -> !a.alive());
        if (level.getGameTime() % 20 == 0) {
            pending.addAll(level.getEntities(EntityTypeTest.forClass(Zombie.class),
                    z -> z.isAlive() && z.getTags().contains(ZombieTactics.TAG)));
        }
        for (Zombie z : pending) {
            if (!z.isAddedToLevel() || !z.isAlive() || !z.getTags().contains(ZombieTactics.TAG)
                    || agents.containsKey(z.getUUID())) {
                continue;
            }
            if (z.goalSelector.getAvailableGoals().stream().noneMatch(g -> g.getGoal() instanceof TacticalGoal)) {
                TacticalEvents.attach(z);
            }
            ZombieAgent a = new ZombieAgent(z);
            agents.put(z.getUUID(), a);
            join(a);
        }
        pending.clear();
    }

    public void track(Zombie z) {
        pending.add(z);
    }

    private void join(ZombieAgent a) {
        Squad best = null;
        double bd = 24.0 * 24.0;
        for (Squad s : squads) {
            if (s.members.size() >= Settings.MAX_SQUAD_SIZE) {
                continue;
            }
            double d = s.centroid.distanceToSqr(a.zombie.position());
            if (d < bd) {
                bd = d;
                best = s;
            }
        }
        if (best == null) {
            best = new Squad(nextId++, level.getGameTime());
            best.centroid = a.zombie.position();
            squads.add(best);
        }
        best.members.add(a);
        a.squad = best;
    }

    private void merge(long now) {
        for (int i = 0; i < squads.size(); i++) {
            Squad a = squads.get(i);
            if (!mergeable(a)) {
                continue;
            }
            for (int j = i + 1; j < squads.size(); j++) {
                Squad b = squads.get(j);
                if (!mergeable(b) || a.members.size() + b.members.size() > Settings.MAX_SQUAD_SIZE) {
                    continue;
                }
                if (a.centroid.distanceToSqr(b.centroid) < 14.0 * 14.0) {
                    Squad big = a.members.size() >= b.members.size() ? a : b;
                    Squad small = big == a ? b : a;
                    for (ZombieAgent z : small.members) {
                        z.squad = big;
                        big.members.add(z);
                    }
                    small.members.clear();
                    big.note = "слияние отрядов";
                    squads.remove(small);
                    return;
                }
            }
        }
    }

    private static boolean mergeable(Squad s) {
        return s.phase == Squad.Phase.GATHER || s.phase == Squad.Phase.RETREAT;
    }

    private void applyPause() {
        for (ZombieAgent a : agents.values()) {
            if (a.zombie.isNoAi() != Settings.paused) {
                a.zombie.setNoAi(Settings.paused);
            }
        }
    }

    private void sendDebug() {
        List<ServerPlayer> viewers = new ArrayList<>();
        for (ServerPlayer p : level.players()) {
            if (p.hasPermissions(2)) {
                viewers.add(p);
            }
        }
        List<SquadDebugPayload.VoiceInfo> voices = new ArrayList<>();
        for (ServerPlayer p : level.players()) {
            VoiceHearing.Sample v = VoiceHearing.active(p.getUUID());
            if (v != null) {
                voices.add(new SquadDebugPayload.VoiceInfo(p.getId(), (float) v.range(), v.whisper(), (short) v.db()));
            }
        }
        List<SquadDebugPayload.NoiseInfo> noises = new ArrayList<>();
        long gt = level.getGameTime();
        for (Noise.Event e : Noise.recent(level, gt, 30)) {
            noises.add(new SquadDebugPayload.NoiseInfo((float) e.pos().x, (float) e.pos().y, (float) e.pos().z,
                    (float) e.radius(), e.sharp(), (byte) Math.min(127, gt - e.tick())));
        }
        if (viewers.isEmpty() || (squads.isEmpty() && voices.isEmpty() && noises.isEmpty())) {
            return;
        }
        List<SquadDebugPayload.SquadInfo> infos = new ArrayList<>();
        int budget = 250;
        for (Squad s : squads) {
            if (budget <= 0 || infos.size() >= 40) {
                break;
            }
            List<SquadDebugPayload.MemberInfo> ms = new ArrayList<>();
            for (ZombieAgent a : s.members) {
                if (budget-- <= 0) {
                    break;
                }
                ms.add(new SquadDebugPayload.MemberInfo(a.zombie.getId(), (byte) a.role.ordinal(),
                        a.waypoint != null, a.waypoint != null ? a.waypoint.getX() : 0,
                        a.waypoint != null ? a.waypoint.getY() : 0, a.waypoint != null ? a.waypoint.getZ() : 0,
                        a.inPlace, a.waypointHidden, (byte) Math.min(100, (int) (a.awareness * 100)),
                        level.getGameTime() - a.heardTick < 20, (byte) a.alert.ordinal()));
            }
            infos.add(new SquadDebugPayload.SquadInfo(s.id, (byte) s.tactic.ordinal(), (byte) s.phase.ordinal(),
                    s.centroid.x, s.centroid.y, s.centroid.z, s.target != null,
                    s.target != null ? s.target.getX() : 0, s.target != null ? s.target.getY() : 0,
                    s.target != null ? s.target.getZ() : 0,
                    s.hasKnown(level.getGameTime()), s.knownPos.x, s.knownPos.y, s.knownPos.z,
                    s.knownDir.x, s.knownDir.z, s.note, ms));
        }
        for (ServerPlayer p : viewers) {
            Perception.Zones z = Perception.zones(p, level);
            float[] zones = {(float) z.centralHalf(), (float) z.centralRange(), (float) z.mainHalf(),
                    (float) z.mainRange(), (float) z.periphHalf(), (float) z.periphRange()};
            PacketDistributor.sendToPlayer(p, new SquadDebugPayload(infos, zones, voices, noises));
        }
    }
}
