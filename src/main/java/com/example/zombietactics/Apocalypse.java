package com.example.zombietactics;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

@EventBusSubscriber(modid = ZombieTactics.MODID)
public final class Apocalypse {
    private static final int INTERVAL = 40;
    private static final double NEAR = 96.0;

    private Apocalypse() {}

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !Settings.apocalypse || Settings.paused
                || level.dimension() != Level.OVERWORLD || level.getGameTime() % INTERVAL != 0) {
            return;
        }
        SquadManager manager = SquadManager.of(level);
        int total = manager.agents.size();
        for (ServerPlayer p : level.players()) {
            if (total >= Settings.APOCALYPSE_GLOBAL_MAX) {
                return;
            }
            if (!p.isAlive() || p.isSpectator()) {
                continue;
            }
            int near = 0;
            for (ZombieAgent a : manager.agents.values()) {
                if (a.alive() && a.zombie.distanceToSqr(p) < NEAR * NEAR) {
                    near++;
                }
            }
            com.example.zombietactics.learning.Profile prof = Settings.learning
                    ? com.example.zombietactics.learning.HordeMind.profile(level, p) : null;
            double scale = com.example.zombietactics.learning.Evolution
                    .hordeScale(com.example.zombietactics.learning.Evolution.day(level), prof);
            int cap = Math.max(6, (int) Math.round(Settings.apocalypseMax * scale));
            boolean night = !level.isDay() || level.isThundering();
            if (!night) {
                cap = Math.max(2, (int) Math.round(cap * Settings.DAY_CAP_SHARE));
            }
            if (near >= cap) {
                continue;
            }
            if (level.random.nextDouble() > (night ? 1.0 : Settings.DAY_SPAWN_CHANCE)) {
                continue;
            }
            int want = night
                    ? Math.min(cap - near,
                            Math.max(2, (int) Math.round((3 + level.random.nextInt(6)) * (0.45 + 0.55 * scale))))
                    : Math.min(cap - near, 1 + level.random.nextInt(2));
            total += spawnGroup(level, p, want, !night);
        }
    }

    private static int spawnGroup(ServerLevel level, ServerPlayer p, int count, boolean plainOnly) {
        double ang = level.random.nextDouble() * Math.PI * 2.0;
        double dist = 34.0 + level.random.nextDouble() * 26.0;
        double cx = p.getX() + Math.cos(ang) * dist;
        double cz = p.getZ() + Math.sin(ang) * dist;
        int spawned = 0;
        for (int i = 0; i < count; i++) {
            for (int attempt = 0; attempt < 4; attempt++) {
                int x = (int) Math.floor(cx + (level.random.nextDouble() - 0.5) * 9.0);
                int z = (int) Math.floor(cz + (level.random.nextDouble() - 0.5) * 9.0);
                BlockPos column = new BlockPos(x, p.getBlockY(), z);
                if (!level.hasChunkAt(column)) {
                    continue;
                }
                int hint = level.canSeeSky(p.blockPosition())
                        ? level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) : p.getBlockY();
                BlockPos pos = Ground.groundAt(level, x, z, hint);
                if (pos == null || !level.isPositionEntityTicking(pos)) {
                    continue;
                }
                double d = Math.sqrt(p.distanceToSqr(Vec3.atCenterOf(pos)));
                if (d < 30.0 || (d < 48.0 && Perception.opacity(level, p.getEyePosition(), Vec3.atCenterOf(pos).add(0, 1.6, 0)) < 0.5)) {
                    continue;
                }
                if (HordeSpawner.spawnOne(level, pos, false, plainOnly)) {
                    spawned++;
                    break;
                }
            }
        }
        return spawned;
    }
}
