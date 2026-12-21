package com.example.zombietactics;

import com.example.zombietactics.ZombieAgent.Role;
import com.example.zombietactics.TacticStats.Outcome;
import com.example.zombietactics.learning.Evolution;
import com.example.zombietactics.learning.HordeMind;
import com.example.zombietactics.learning.Learning;
import com.example.zombietactics.learning.Profile;
import com.example.zombietactics.learning.Skill;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public class Squad {
    public enum Phase {
        GATHER("СБОР"), POSITION("МАНЁВР"), ASSAULT("АТАКА"), RETREAT("ОТХОД"), SEARCH("ПОИСК");

        public final String label;

        Phase(String label) {
            this.label = label;
        }
    }

    private record Spot(BlockPos pos, double score, boolean hidden) {}

    public final int id;
    public final List<ZombieAgent> members = new ArrayList<>();
    public Tactic tactic = Tactic.SWARM;
    public Phase phase = Phase.GATHER;
    public Vec3 centroid = Vec3.ZERO;
    @Nullable
    public Player target;
    public String note = "";

    @Nullable
    public Player knownPlayer;
    public Vec3 knownPos = Vec3.ZERO;
    public long lastContactTick = -100000;
    public long lastVisualTick = -100000;
    public Vec3 lastVisualPos = Vec3.ZERO;
    public Vec3 knownDir = Vec3.ZERO;
    private long lastUpdateTick;

    public double iq = 0.5;
    private final Map<Learning.DeathKind, Integer> deaths = new EnumMap<>(Learning.DeathKind.class);
    private long lastSightHook;
    public long nextVoice;
    public long lastCombatSound = -100000;
    private long lureNoiseTick = -100000;

    private int searchStage = -1;
    private long searchStageStart;
    private Vec3 searchCenter = Vec3.ZERO;
    private List<BlockPos> searchSpots = new ArrayList<>();

    private long phaseStart;
    private long lastPlan = -1000;
    private Vec3 planTargetPos = Vec3.ZERO;

    private int assaultInitial;
    private int assaultLosses;
    private double assaultDamage;
    private float lastTargetHealth;
    private long assaultStart;

    public Squad(int id, long now) {
        this.id = id;
        this.phaseStart = now;
    }

    public long phaseAge(long now) {
        return now - phaseStart;
    }

    private void setPhase(Phase p, long now, String why) {
        this.phase = p;
        this.phaseStart = now;
        this.note = why;
        if (p == Phase.SEARCH) {
            searchStage = -1;
        }
        setLook(false);
    }

    private void setLook(boolean on) {
        for (ZombieAgent a : members) {
            a.lookAround = on;
        }
    }

    public boolean recentContact(long now) {
        return now - lastContactTick < 40;
    }

    public boolean hasKnown(long now) {
        return knownPlayer != null && now - lastContactTick <= memory(true);
    }

    @Nullable
    public Profile profile(ServerLevel level) {
        if (!Settings.learning || knownPlayer == null) {
            return null;
        }
        return HordeMind.profile(level, knownPlayer);
    }

    private int memory(boolean search) {
        int base = search ? Settings.SEARCH_MEMORY_TICKS : Settings.MEMORY_TICKS;
        return (int) (base * (0.6 + 0.4 * iq));
    }

    private int lostSightTicks() {
        return (int) (Settings.LOST_SIGHT_TICKS * (0.6 + 0.4 * iq));
    }

    @Nullable
    public Vec3 goalOf(ZombieAgent a) {
        if (phase == Phase.ASSAULT && target != null) {
            return target.position();
        }
        if (a.waypoint != null && a.role != Role.IDLE && a.role != Role.PATROL && a.role != Role.RALLY) {
            return Vec3.atBottomCenterOf(a.waypoint);
        }
        return null;
    }

    public void onMemberDeath(DamageSource src) {
        deaths.merge(Learning.kindOf(src), 1, Integer::sum);
    }

    public void update(ServerLevel level, long now, TacticSelector selector) {
        int before = members.size();
        members.removeIf(a -> !a.alive());
        if (phase == Phase.ASSAULT) {
            assaultLosses += before - members.size();
        }
        if (members.isEmpty()) {
            if (phase == Phase.ASSAULT) {
                finishEpisode(Outcome.SQUAD_WIPED, now);
            }
            return;
        }
        centroid = computeCentroid();
        iq = Evolution.iq(Evolution.day(level), profile(level));
        senses(level, now);
        target = findTarget(level, now);

        switch (phase) {
            case GATHER -> updateGather(level, now, selector);
            case POSITION -> updatePosition(level, now);
            case ASSAULT -> updateAssault(level, now);
            case RETREAT -> updateRetreat(level, now);
            case SEARCH -> updateSearch(level, now);
        }
        updateAlerts(now);
    }

    private Vec3 computeCentroid() {
        double x = 0;
        double y = 0;
        double z = 0;
        for (ZombieAgent a : members) {
            x += a.zombie.getX();
            y += a.zombie.getY();
            z += a.zombie.getZ();
        }
        int n = members.size();
        return new Vec3(x / n, y / n, z / n);
    }

    @Nullable
    private Player findTarget(ServerLevel level, long now) {
        if (!Settings.realVision) {
            Player p = level.getNearestPlayer(centroid.x, centroid.y, centroid.z, 64.0,
                    pl -> pl.isAlive() && !pl.isSpectator());
            if (p != null) {
                contact(p, p.position(), now, true);
            }
            return p;
        }
        Player k = knownPlayer;
        if (k == null || !k.isAlive() || k.isSpectator() || k.level() != level
                || now - lastContactTick > memory(phase == Phase.SEARCH)) {
            return null;
        }
        return k;
    }

    private void contact(Player p, Vec3 pos, long now, boolean visual) {
        if (visual && now > lastVisualTick) {
            long dt = now - lastVisualTick;
            if (knownPlayer == p && dt <= 40) {
                Vec3 d = new Vec3(pos.x - lastVisualPos.x, 0, pos.z - lastVisualPos.z);
                double len = d.length();
                knownDir = len / dt > 0.04 ? d.scale(1.0 / len) : Vec3.ZERO;
            } else {
                knownDir = Vec3.ZERO;
            }
            lastVisualPos = pos;
        }
        knownPlayer = p;
        knownPos = pos;
        lastContactTick = now;
        if (visual) {
            lastVisualTick = now;
            if (now - lastSightHook >= 20 && p instanceof ServerPlayer && !members.isEmpty()
                    && members.get(0).zombie.level() instanceof ServerLevel sl) {
                lastSightHook = now;
                Learning.sight(sl, this, p, now);
            }
        }
    }

    private Vec3 targetPos() {
        boolean visual = !Settings.realVision || lastUpdateTick - lastVisualTick <= 60;
        return visual && target != null ? target.position() : knownPos;
    }

    private void senses(ServerLevel level, long now) {
        lastUpdateTick = now;
        for (ZombieAgent a : members) {
            if (a.recentlyHurt() && a.zombie.getLastHurtByMob() instanceof Player hitter
                    && hitter.isAlive() && !hitter.isSpectator()) {
                a.confirmedTick = now;
                contact(hitter, hitter.position(), now, true);
            }
        }
        List<ServerPlayer> players = new ArrayList<>();
        for (ServerPlayer sp : level.players()) {
            if (sp.isAlive() && !sp.isSpectator() && sp.distanceToSqr(centroid) < 100.0 * 100.0) {
                players.add(sp);
            }
        }
        List<Noise.Event> noises = Noise.recent(level, now, 24);
        for (ZombieAgent a : members) {
            boolean noticing = a.reactionDue >= 0 && now < a.reactionDue;
            if (!noticing && ((now / 5) + a.zombie.getId()) % 2 != 0) {
                continue;
            }
            if (players.isEmpty()) {
                a.awareness = Math.max(0.0, a.awareness - 0.25);
                a.reactionDue = -1;
                continue;
            }
            Player seen = Perception.see(a, level, players);
            if (seen != null) {
                if (a.reactionDue < 0) {
                    a.reactionDue = now + reactionDelay(a, seen);
                }
                if (now >= a.reactionDue) {
                    a.confirmedTick = now;
                    contact(seen, seen.position(), now, true);
                }
            } else {
                a.reactionDue = -1;
                if (a.awareness >= 0.25 && a.glimpse != null) {
                    double err = a.zombie.distanceTo(a.glimpse) * 0.15;
                    a.suspectPos = a.glimpse.position().add((a.zombie.getRandom().nextDouble() - 0.5) * 2.0 * err, 0.0,
                            (a.zombie.getRandom().nextDouble() - 0.5) * 2.0 * err);
                    a.suspectTick = now;
                }
            }
            Perception.Heard heard = Perception.hear(a, level, players);
            if (heard != null) {
                onHeard(a, heard, now);
            }
            for (Noise.Event ev : noises) {
                if (ev.id() > a.lastNoiseId) {
                    onNoise(level, a, ev, now);
                }
            }
            a.lastNoiseId = Math.max(a.lastNoiseId, Noise.lastId());
        }
    }

    private long reactionDelay(ZombieAgent a, Player p) {
        double d = a.zombie.distanceTo(p);
        int base = 4 + (int) Math.round(8.0 * Math.min(1.0, d / 30.0));
        double v = Math.max(4, Math.min(12, base + a.zombie.getRandom().nextInt(3) - 1));
        return Math.max(3L, Math.round(v * (2.0 - 1.2 * iq)));
    }

    private void onHeard(ZombieAgent a, Perception.Heard h, long now) {
        a.heardTick = now;
        if (h.distance() <= 3.5 && h.loss() < 3.0) {
            a.confirmedTick = now;
            contact(h.player(), h.pos(), now, true);
            return;
        }
        a.suspectPos = h.pos();
        a.suspectTick = now;
        if (h.loud()) {
            if (now - lastVisualTick > 20) {
                contact(h.player(), h.pos(), now, false);
            }
            return;
        }
        quietNoise(a, h.player(), h.pos(), now);
    }

    private void quietNoise(ZombieAgent a, Player src, Vec3 pos, long now) {
        if (now - a.lastQuietTick > 20) {
            a.quietCount = now - a.lastQuietTick > 200 ? 1 : a.quietCount + 1;
            a.quietStart = now;
        }
        a.lastQuietTick = now;
        if (a.quietCount >= 3 || now - a.quietStart > 60) {
            a.quietCount = 0;
            a.quietStart = now;
            if (now - lastVisualTick > 20) {
                contact(src, pos, now, false);
            }
        }
    }

    private void onNoise(ServerLevel level, ZombieAgent a, Noise.Event ev, long now) {
        Player src = ev.source() == null ? null : level.getPlayerByUUID(ev.source());
        if (src == null) {
            src = level.getNearestPlayer(ev.pos().x, ev.pos().y, ev.pos().z, 64.0,
                    pl -> pl.isAlive() && !pl.isSpectator());
        }
        if (src == null || !src.isAlive() || src.isSpectator()) {
            return;
        }
        Vec3 ear = a.zombie.getEyePosition();
        double dist = ear.distanceTo(ev.pos());
        double radius = ev.radius() * Settings.HEARING_BOOST * (a.alerted(now) ? Settings.ALERT_BOOST : 1.0);
        if (dist > radius) {
            return;
        }
        double mask = Acoustics.maskDb(level, ear, ev.pos(), ev.tick());
        double cave = Settings.caveEcho
                ? Math.min(Acoustics.caveFactor(level, ev.pos()), Acoustics.caveFactor(level, ear)) : 0.0;
        if (dist > radius * Math.max(0.0, 1.0 - mask / 30.0) * (1.0 + 0.35 * cave)) {
            return;
        }
        Acoustics.Path path = Acoustics.bestPath(level, ev.pos(), ear);
        double loss = path.loss();
        double eff = radius * Math.max(0.0, 1.0 - (loss + mask) / 30.0) * (1.0 + 0.35 * cave);
        if (dist > eff) {
            return;
        }
        double err = Acoustics.localizationError(dist, loss) * (1.0 + cave);
        Vec3 where = path.apparent() != null ? path.apparent() : ev.pos();
        Vec3 pos = where.add((a.zombie.getRandom().nextDouble() - 0.5) * 2.0 * err, 0.0,
                (a.zombie.getRandom().nextDouble() - 0.5) * 2.0 * err);
        a.heardTick = now;
        a.suspectPos = pos;
        a.suspectTick = now;
        boolean alarming = ev.sharp() || ev.radius() >= 17.0 || (ev.radius() >= 11.0 && dist <= eff * 0.75);
        boolean farFromSource = src.position().distanceToSqr(pos) > 12.0 * 12.0;
        if (alarming) {
            if (farFromSource && decoy(level, src)) {
                return;
            }
            if (farFromSource) {
                lureNoiseTick = now;
            }
            if (now - lastVisualTick > 20) {
                contact(src, pos, now, false);
            }
            return;
        }
        quietNoise(a, src, pos, now);
    }

    private boolean decoy(ServerLevel level, Player src) {
        if (!Settings.learning) {
            return false;
        }
        double lure = HordeMind.profile(level, src).skill(Skill.LURE);
        return lure >= 0.05 && level.random.nextDouble() < lure * 0.8;
    }

    private void updateAlerts(long now) {
        for (ZombieAgent a : members) {
            ZombieAgent.Alert al;
            if (phase == Phase.ASSAULT || phase == Phase.POSITION || phase == Phase.RETREAT) {
                al = ZombieAgent.Alert.COMBAT;
            } else if (phase == Phase.SEARCH) {
                al = ZombieAgent.Alert.INVESTIGATE;
            } else if (target != null) {
                al = now - lastVisualTick <= 60 ? ZombieAgent.Alert.COMBAT : ZombieAgent.Alert.INVESTIGATE;
            } else {
                al = now - a.suspectTick < 60 ? ZombieAgent.Alert.SUSPICIOUS : ZombieAgent.Alert.CALM;
            }
            a.alert = al;
        }
    }

    private void releaseTargets() {
        for (ZombieAgent a : members) {
            if (!a.recentlyHurt()) {
                a.zombie.setTarget(null);
            }
        }
    }

    private double minDistanceToTarget() {
        double best = Double.MAX_VALUE;
        for (ZombieAgent a : members) {
            best = Math.min(best, a.zombie.distanceTo(target));
        }
        return best;
    }

    private boolean anyAttackedByPlayer() {
        for (ZombieAgent a : members) {
            if (a.recentlyHurt() && a.zombie.getLastHurtByMob() instanceof Player) {
                return true;
            }
        }
        return false;
    }

    private void markInPlace(double radius) {
        double r2 = radius * radius;
        for (ZombieAgent a : members) {
            if (a.waypoint == null) {
                a.inPlace = true;
                continue;
            }
            double dx = a.waypoint.getX() + 0.5 - a.zombie.getX();
            double dz = a.waypoint.getZ() + 0.5 - a.zombie.getZ();
            double dy = a.waypoint.getY() - a.zombie.getY();
            a.inPlace = dx * dx + dz * dz < r2 && Math.abs(dy) < 3.0;
        }
    }

    private double inPlaceFraction(Role role) {
        int total = 0;
        int ready = 0;
        for (ZombieAgent a : members) {
            if (role != null && a.role != role) {
                continue;
            }
            total++;
            if (a.inPlace) {
                ready++;
            }
        }
        return total == 0 ? 1.0 : (double) ready / total;
    }

    @javax.annotation.Nullable
    private BlockPos patrolPoint;
    private long patrolPicked = -1000;

    private void patrol(ServerLevel level, long now) {
        boolean arrived = inPlaceFraction(Role.PATROL) >= 0.7;
        if (patrolPoint == null || now - patrolPicked > 500 || (arrived && now - patrolPicked > 120)) {
            double ang = level.random.nextDouble() * Math.PI * 2.0;
            if (Settings.hordeDrift && level.random.nextDouble() < 0.5) {
                Player np = level.getNearestPlayer(centroid.x, centroid.y, centroid.z, 128.0,
                        pl -> pl.isAlive() && !pl.isSpectator());
                if (np != null && np.distanceToSqr(centroid) > 30.0 * 30.0) {
                    ang = Math.atan2(np.getZ() - centroid.z, np.getX() - centroid.x)
                            + (level.random.nextDouble() - 0.5) * 0.8;
                }
            }
            double r = 10.0 + level.random.nextDouble() * 12.0;
            patrolPoint = Ground.groundAt(level, (int) Math.floor(centroid.x + Math.cos(ang) * r),
                    (int) Math.floor(centroid.z + Math.sin(ang) * r), (int) Math.floor(centroid.y));
            patrolPicked = now;
        }
        if (patrolPoint == null) {
            for (ZombieAgent a : members) {
                a.order(Role.IDLE, null, false);
                a.inPlace = true;
            }
            return;
        }
        fanAround(level, Vec3.atCenterOf(patrolPoint), members.size(), Role.PATROL);
        markInPlace(3.5);
    }

    private void updateGather(ServerLevel level, long now, TacticSelector selector) {
        releaseTargets();
        if (target == null || target.distanceToSqr(centroid) > Settings.ENGAGE_RANGE * Settings.ENGAGE_RANGE) {
            patrol(level, now);
            phaseStart = now;
            note = "патруль";
            return;
        }

        BlockPos rally = Ground.groundAt(level, (int) Math.floor(centroid.x), (int) Math.floor(centroid.z),
                (int) Math.floor(centroid.y));
        for (ZombieAgent a : members) {
            a.order(Role.RALLY, rally, false);
        }
        markInPlace(7.0);

        if (minDistanceToTarget() < 10.0 && (!Settings.realVision || now - lastVisualTick < 60)) {
            beginAssault(level, now, "внезапный контакт");
            return;
        }
        long age = now - phaseStart;
        boolean gathered = inPlaceFraction(null) >= 0.5 + 0.3 * iq;
        boolean timeout = age > 200;
        if (!gathered && !timeout) {
            note = "собираются";
            return;
        }
        if (members.size() < Settings.MIN_ASSAULT_SIZE && age < 600 && target.distanceTo(members.get(0).zombie) > 24.0) {
            note = "ждут подкрепления";
            return;
        }
        if (Settings.realVision && now - lastVisualTick > 60) {
            setPhase(Phase.SEARCH, now, "идут на звук / последнее место");
            return;
        }
        tactic = selector.choose(this, target, level);
        if (tactic == Tactic.SWARM) {
            beginAssault(level, now, "тактика: толпа");
            return;
        }
        setPhase(Phase.POSITION, now, "тактика: " + tactic.label);
        lastPlan = -1000;
        plan(level, now);
    }

    private void updatePosition(ServerLevel level, long now) {
        releaseTargets();
        if (target == null) {
            setPhase(Phase.GATHER, now, "цель потеряна");
            return;
        }
        if (Settings.realVision && now - lastVisualTick > 100) {
            setPhase(Phase.SEARCH, now, "потеряли игрока из виду");
            return;
        }
        if (now - lastPlan > 60 || targetPos().distanceToSqr(planTargetPos) > 25.0) {
            plan(level, now);
        }
        markInPlace(3.5);

        if (minDistanceToTarget() < 7.0 && (!Settings.realVision || now - lastVisualTick < 60)) {
            beginAssault(level, now, "контакт во время манёвра");
            return;
        }
        if (anyAttackedByPlayer()) {
            beginAssault(level, now, "игрок атаковал отряд");
            return;
        }
        boolean ready = flankSearch == null && switch (tactic) {
            case FLANK, AMBUSH -> inPlaceFraction(Role.FLANKER) >= 0.75;
            case ENCIRCLE -> inPlaceFraction(null) >= 0.7;
            default -> true;
        };
        if (ready) {
            beginAssault(level, now, "позиции заняты");
        } else if (now - phaseStart > 500) {
            beginAssault(level, now, "таймаут манёвра");
        } else {
            note = "расходятся по позициям";
        }
    }

    private void beginAssault(ServerLevel level, long now, String why) {
        if (Settings.realVision && now - lastVisualTick > lostSightTicks()) {
            setPhase(Phase.SEARCH, now, "нет зрительного контакта: идут на последнее место");
            return;
        }
        setPhase(Phase.ASSAULT, now, why);
        com.example.zombietactics.sound.ZombieVoice.combat(level, this, now);
        deaths.clear();
        assaultInitial = members.size();
        assaultLosses = 0;
        assaultDamage = 0;
        assaultStart = now;
        lastTargetHealth = target != null ? target.getHealth() : 0;
    }

    private void updateAssault(ServerLevel level, long now) {
        if (knownPlayer != null && !knownPlayer.isAlive()) {
            finishEpisode(Outcome.PLAYER_KILLED, now);
            knownPlayer = null;
            return;
        }
        if (target == null) {
            finishEpisode(Outcome.TARGET_LOST, now);
            return;
        }
        if (Settings.realVision && now - lastVisualTick > lostSightTicks()) {
            Learning.lostSight(level, this, now);
            finishEpisode(Outcome.TARGET_LOST, now);
            setPhase(Phase.SEARCH, now, "потеряли игрока из виду");
            return;
        }
        float h = target.getHealth();
        if (h < lastTargetHealth) {
            assaultDamage += lastTargetHealth - h;
        }
        lastTargetHealth = h;

        boolean battered = assaultInitial >= 4 && members.size() <= Math.max(1, (int) (assaultInitial * 0.35));
        if (battered && h > target.getMaxHealth() * 0.5F) {
            finishEpisode(Outcome.RETREATED, now);
            setPhase(Phase.RETREAT, now, "потери " + assaultLosses + " из " + assaultInitial);
            return;
        }
        for (ZombieAgent a : members) {
            a.order(Role.ASSAULT, null, false);
            a.zombie.setTarget(target);
        }
        note = "атакуют";
    }

    private void finishEpisode(Outcome outcome, long now) {
        double reward = TacticStats.GLOBAL.record(tactic, outcome, assaultDamage, assaultLosses, now - assaultStart);
        if (!members.isEmpty() && members.get(0).zombie.level() instanceof ServerLevel sl) {
            Learning.analyzeRaid(sl, this, outcome, reward, assaultInitial, assaultLosses, deaths, now);
        } else if (knownPlayer != null && knownPlayer.level() instanceof ServerLevel sl2) {
            Learning.analyzeRaid(sl2, this, outcome, reward, assaultInitial, assaultLosses, deaths, now);
        }
        deaths.clear();
        note = outcome.label + ", награда " + String.format("%.1f", reward);
        releaseTargets();
        if (phase != Phase.RETREAT) {
            phase = Phase.GATHER;
            phaseStart = now;
        }
    }

    private void updateRetreat(ServerLevel level, long now) {
        releaseTargets();
        if (target == null) {
            setPhase(Phase.GATHER, now, "отошли, цели нет");
            return;
        }
        Vec3 away = new Vec3(centroid.x - target.getX(), 0, centroid.z - target.getZ());
        away = away.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : away.normalize();
        Vec3 p = target.position().add(away.scale(32.0));
        BlockPos spot = Ground.groundAt(level, (int) Math.floor(p.x), (int) Math.floor(p.z), (int) Math.floor(centroid.y));
        for (ZombieAgent a : members) {
            a.order(Role.RETREAT, spot, false);
        }
        markInPlace(6.0);
        if (inPlaceFraction(null) >= 0.7 || now - phaseStart > 300) {
            setPhase(Phase.GATHER, now, "отошли, собираются заново");
        }
    }

    private void updateSearch(ServerLevel level, long now) {
        releaseTargets();
        if (target == null) {
            knownPlayer = null;
            setPhase(Phase.GATHER, now, "потеряли игрока");
            return;
        }
        if (now - lastVisualTick <= 30) {
            setPhase(Phase.GATHER, now, "снова увидели игрока");
            return;
        }
        if (searchStage < 0 || knownPos.distanceToSqr(searchCenter) > 36.0) {
            searchCenter = knownPos;
            searchStage = 0;
            searchStageStart = now;
            searchSpots = new ArrayList<>();
        }
        int n = members.size();
        switch (searchStage) {
            case 0 -> {
                fanAround(level, searchCenter, n, Role.SEARCH);
                markInPlace(3.0);
                note = "идут на последнее место / звук";
                if (inPlaceFraction(null) >= 0.6 || now - searchStageStart > 240) {
                    searchStage = 1;
                    searchStageStart = now;
                    if (now - lureNoiseTick < 1500 && target.position().distanceToSqr(searchCenter) > 14.0 * 14.0) {
                        Learning.lured(level, this);
                        lureNoiseTick = -100000;
                    }
                }
            }
            case 1 -> {
                fanAround(level, searchCenter, n, Role.SEARCH);
                markInPlace(3.0);
                setLook(true);
                note = "осматриваются";
                if (now - searchStageStart > 50) {
                    searchStage = 2;
                    searchStageStart = now;
                    searchSpots = pickCoverSpots(level, n);
                }
            }
            default -> {
                if (searchSpots.isEmpty()) {
                    fanAround(level, searchCenter.add(knownDir.scale(4.0)), n, Role.SEARCH);
                } else {
                    for (int i = 0; i < n; i++) {
                        members.get(i).order(Role.SEARCH, searchSpots.get(i % searchSpots.size()), false);
                    }
                }
                markInPlace(2.5);
                for (ZombieAgent a : members) {
                    a.lookAround = a.inPlace;
                }
                note = "прочёсывают кусты и углы";
                if (now - searchStageStart > (long) (80 + 180 * iq)) {
                    knownPlayer = null;
                    setPhase(Phase.GATHER, now, "никого не нашли");
                }
            }
        }
    }

    private void fanAround(ServerLevel level, Vec3 center, int n, Role role) {
        for (int i = 0; i < n; i++) {
            double ang = i * (Math.PI * 2 / n);
            double r = n == 1 ? 0.0 : 2.5 + (i % 3);
            BlockPos g = Ground.groundAt(level, (int) Math.floor(center.x + Math.cos(ang) * r),
                    (int) Math.floor(center.z + Math.sin(ang) * r), (int) Math.floor(center.y));
            ZombieAgent a = members.get(i);
            a.order(role, g != null ? g : a.zombie.blockPosition(), false);
        }
    }

    private List<BlockPos> pickCoverSpots(ServerLevel level, int count) {
        Vec3 c = searchCenter.add(knownDir.scale(4.0));
        List<Spot> cands = new ArrayList<>();
        for (int i = 0; i < 30; i++) {
            double ang = level.random.nextDouble() * Math.PI * 2.0;
            double r = 3.0 + level.random.nextDouble() * 6.0;
            BlockPos g = Ground.groundAt(level, (int) Math.floor(c.x + Math.cos(ang) * r),
                    (int) Math.floor(c.z + Math.sin(ang) * r), (int) Math.floor(c.y));
            if (g != null) {
                cands.add(new Spot(g, coverScore(level, g) + level.random.nextDouble() * 0.5, false));
            }
        }
        cands.sort((x, y) -> Double.compare(y.score, x.score));
        List<BlockPos> out = new ArrayList<>();
        for (Spot sp : cands) {
            if (out.size() >= Math.max(1, count)) {
                break;
            }
            boolean spaced = true;
            for (BlockPos o : out) {
                if (o.distSqr(sp.pos) < 9.0) {
                    spaced = false;
                    break;
                }
            }
            if (spaced) {
                out.add(sp.pos);
            }
        }
        return out;
    }

    private static double coverScore(ServerLevel level, BlockPos g) {
        double score = 0.0;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) {
                    continue;
                }
                BlockPos np = g.offset(dx, 1, dz);
                BlockState bs = level.getBlockState(np);
                score += Perception.blockOpacity(level, np, bs) * 0.6;
            }
        }
        return score;
    }

    private void plan(ServerLevel level, long now) {
        lastPlan = now;
        if (target == null) {
            return;
        }
        planTargetPos = targetPos();
        flankSearch = null;
        switch (tactic) {
            case FLANK -> planFlank(level);
            case ENCIRCLE -> planEncircle(level);
            case AMBUSH -> planAmbush(level);
            default -> {
            }
        }
    }

    private Vec3 horizontalDirTo(Vec3 from, Vec3 to) {
        Vec3 d = new Vec3(to.x - from.x, 0, to.z - from.z);
        return d.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : d.normalize();
    }

    private void planFlank(ServerLevel level) {
        Vec3 tp = targetPos();
        Vec3 toSquad = horizontalDirTo(tp, centroid);
        Vec3 lateral = new Vec3(-toSquad.z, 0, toSquad.x);

        List<ZombieAgent> sorted = new ArrayList<>(members);
        sorted.sort(Comparator.comparingDouble(a -> a.zombie.distanceToSqr(tp)));
        int frontCount = Math.max(1, (int) Math.ceil(sorted.size() * 0.4));
        List<ZombieAgent> front = new ArrayList<>(sorted.subList(0, frontCount));
        List<ZombieAgent> flankers = new ArrayList<>(sorted.subList(frontCount, sorted.size()));

        Vec3 stage = tp.add(toSquad.scale(13.0));
        for (int i = 0; i < front.size(); i++) {
            Vec3 p = stage.add(lateral.scale((i - (front.size() - 1) / 2.0) * 2.0));
            BlockPos g = Ground.groundAt(level, (int) Math.floor(p.x), (int) Math.floor(p.z), (int) Math.floor(tp.y));
            ZombieAgent a = front.get(i);
            a.order(Role.FRONT, g != null ? g : a.zombie.blockPosition(), false);
        }

        startFlankSearch(level, flankers.size(), spots -> {
            List<ZombieAgent> free = new ArrayList<>(flankers);
            free.removeIf(a -> !a.alive() || !members.contains(a));
            for (Spot s : spots) {
                if (free.isEmpty()) {
                    break;
                }
                ZombieAgent best = free.get(0);
                double bd = Double.MAX_VALUE;
                for (ZombieAgent a : free) {
                    double d = a.zombie.distanceToSqr(Vec3.atCenterOf(s.pos));
                    if (d < bd) {
                        bd = d;
                        best = a;
                    }
                }
                free.remove(best);
                best.order(Role.FLANKER, s.pos, s.hidden);
            }
            for (ZombieAgent a : free) {
                a.order(Role.FRONT, a.zombie.blockPosition(), false);
            }
        });
    }

    private void planAmbush(ServerLevel level) {
        Vec3 tp = targetPos();
        Profile pf = profile(level);
        Vec3 toSquad = horizontalDirTo(tp, centroid);
        Vec3 lateral = new Vec3(-toSquad.z, 0, toSquad.x);
        List<ZombieAgent> sorted = new ArrayList<>(members);
        sorted.sort(Comparator.comparingDouble(a -> a.zombie.distanceToSqr(tp)));
        int frontCount = Math.max(1, (int) Math.ceil(sorted.size() * 0.45));
        List<ZombieAgent> front = new ArrayList<>(sorted.subList(0, frontCount));
        List<ZombieAgent> rest = new ArrayList<>(sorted.subList(frontCount, sorted.size()));

        Vec3 stage = tp.add(toSquad.scale(13.0));
        for (int i = 0; i < front.size(); i++) {
            Vec3 p = stage.add(lateral.scale((i - (front.size() - 1) / 2.0) * 2.0));
            BlockPos g = Ground.groundAt(level, (int) Math.floor(p.x), (int) Math.floor(p.z), (int) Math.floor(tp.y));
            ZombieAgent a = front.get(i);
            a.order(Role.FRONT, g != null ? g : a.zombie.blockPosition(), false);
        }
        List<BlockPos> posts = pf == null ? new ArrayList<>() : Learning.ambushPosts(level, pf, centroid, Math.min(2, rest.size()));
        List<ZombieAgent> free = new ArrayList<>(rest);
        int idx = 0;
        while (!free.isEmpty() && !posts.isEmpty() && idx < free.size() + 8) {
            BlockPos post = posts.get(idx % posts.size());
            ZombieAgent best = free.get(0);
            double bd = Double.MAX_VALUE;
            for (ZombieAgent a : free) {
                double d = a.zombie.distanceToSqr(Vec3.atCenterOf(post));
                if (d < bd) {
                    bd = d;
                    best = a;
                }
            }
            free.remove(best);
            best.order(Role.FLANKER, post, true);
            idx++;
            if (idx >= posts.size() * 2) {
                break;
            }
        }
        if (!free.isEmpty()) {
            startFlankSearch(level, free.size(), spots -> {
                free.removeIf(a -> !a.alive() || !members.contains(a));
                for (Spot s : spots) {
                    if (free.isEmpty()) {
                        break;
                    }
                    ZombieAgent a = free.remove(0);
                    a.order(Role.FLANKER, s.pos, s.hidden);
                }
                for (ZombieAgent a : free) {
                    a.order(Role.FRONT, a.zombie.blockPosition(), false);
                }
            });
        }
    }

    private void startFlankSearch(ServerLevel level, int count, Consumer<List<Spot>> done) {
        if (count <= 0) {
            done.accept(new ArrayList<>());
            return;
        }
        Vec3 tp = targetPos();
        Vec3 look = target.getLookAngle();
        double lookLen = Math.max(1e-4, Math.hypot(look.x, look.z));
        Profile prof = profile(level);
        double hideWeight = 3.0 * (1.0 + 2.0 * (prof == null ? 0.0 : prof.skill(Skill.COVER_FIRE)));
        List<Spot> cands = new ArrayList<>();
        for (double r : new double[] {9.0, 13.0}) {
            for (int deg = 0; deg < 360; deg += 30) {
                double rad = Math.toRadians(deg);
                int x = (int) Math.floor(tp.x + Math.cos(rad) * r);
                int z = (int) Math.floor(tp.z + Math.sin(rad) * r);
                BlockPos g = Ground.groundAt(level, x, z, (int) Math.floor(tp.y));
                if (g == null) {
                    continue;
                }
                Vec3 c = Vec3.atCenterOf(g);
                double hx = c.x - tp.x;
                double hz = c.z - tp.z;
                double hl = Math.max(1e-4, Math.hypot(hx, hz));
                double dot = (look.x * hx + look.z * hz) / (hl * lookLen);
                boolean behind = dot < -0.2;
                boolean hidden = Perception.opacity(level, target.getEyePosition(), c.add(0, 1.2, 0)) >= 0.8;
                double score = (behind ? 2.0 : 0.0) + (hidden ? hideWeight : 0.0)
                        - c.distanceTo(centroid) / 25.0 + level.random.nextDouble() * 0.4;
                cands.add(new Spot(g, score, hidden));
            }
        }
        cands.sort((a, b) -> Double.compare(b.score, a.score));

        flankSearch = new FlankSearch(cands, count, done);
    }

    private static final int PATHS_PER_TICK = 2;

    private static final class FlankSearch {
        final List<Spot> cands;
        final int count;
        final Consumer<List<Spot>> done;
        final List<Spot> result = new ArrayList<>();
        int next;
        int checks;

        FlankSearch(List<Spot> cands, int count, Consumer<List<Spot>> done) {
            this.cands = cands;
            this.count = count;
            this.done = done;
        }
    }

    @Nullable
    private FlankSearch flankSearch;

    void stepFlankSearch() {
        FlankSearch search = flankSearch;
        if (search == null) {
            return;
        }
        if (phase != Phase.POSITION || target == null || members.isEmpty()) {
            flankSearch = null;
            return;
        }
        net.minecraft.world.entity.monster.Zombie probe = null;
        for (ZombieAgent a : members) {
            if (a.alive() && (a.zombie.onGround() || a.zombie.isInWater() || a.zombie.isInLava()
                    || a.zombie.isPassenger())) {
                probe = a.zombie;
                break;
            }
        }
        if (probe == null) {
            return;
        }
        int budget = PATHS_PER_TICK;
        while (budget > 0 && search.next < search.cands.size() && search.result.size() < search.count
                && search.checks <= 12) {
            Spot s = search.cands.get(search.next++);
            boolean spaced = true;
            for (Spot o : search.result) {
                if (o.pos.distSqr(s.pos) < 4.5 * 4.5) {
                    spaced = false;
                    break;
                }
            }
            if (!spaced) {
                continue;
            }
            search.checks++;
            budget--;
            net.minecraft.world.level.pathfinder.Path p = probe.getNavigation().createPath(s.pos, 1);
            if (p != null && p.canReach()) {
                search.result.add(s);
            }
        }
        if (search.next >= search.cands.size() || search.result.size() >= search.count || search.checks > 12) {
            flankSearch = null;
            search.done.accept(search.result);
        }
    }

    private void planEncircle(ServerLevel level) {
        Vec3 tp = targetPos();
        int n = members.size();
        double base = Math.atan2(centroid.z - tp.z, centroid.x - tp.x);
        List<ZombieAgent> sorted = new ArrayList<>(members);
        sorted.sort(Comparator.comparingDouble(a -> relAngle(a, tp, base)));
        for (int i = 0; i < n; i++) {
            double ang = base + i * (Math.PI * 2 / n);
            ZombieAgent a = sorted.get(i);
            BlockPos g = null;
            for (double r : new double[] {11.0, 8.0}) {
                g = Ground.groundAt(level, (int) Math.floor(tp.x + Math.cos(ang) * r),
                        (int) Math.floor(tp.z + Math.sin(ang) * r), (int) Math.floor(tp.y));
                if (g != null) {
                    break;
                }
            }
            a.order(Role.RING, g != null ? g : a.zombie.blockPosition(), false);
        }
    }

    private static double relAngle(ZombieAgent a, Vec3 tp, double base) {
        double ang = Math.atan2(a.zombie.getZ() - tp.z, a.zombie.getX() - tp.x) - base;
        while (ang < 0) {
            ang += Math.PI * 2;
        }
        while (ang >= Math.PI * 2) {
            ang -= Math.PI * 2;
        }
        return ang;
    }
}
