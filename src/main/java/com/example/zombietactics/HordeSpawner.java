package com.example.zombietactics;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.monster.Zombie;

public final class HordeSpawner {
    private HordeSpawner() {}

    public static int spawn(ServerLevel level, ServerPlayer player, int count) {
        int clusters = Math.min(6, Math.max(1, count / 8));
        double baseAngle = level.random.nextDouble() * Math.PI * 2;
        int spawned = 0;
        for (int c = 0; c < clusters; c++) {
            int share = count / clusters + (c < count % clusters ? 1 : 0);
            double angle = baseAngle + c * (Math.PI * 2 / clusters) + (level.random.nextDouble() - 0.5) * 0.5;
            double dist = 28 + level.random.nextDouble() * 10;
            double cx = player.getX() + Math.cos(angle) * dist;
            double cz = player.getZ() + Math.sin(angle) * dist;
            for (int i = 0; i < share; i++) {
                for (int attempt = 0; attempt < 4; attempt++) {
                    int x = (int) Math.floor(cx + (level.random.nextDouble() - 0.5) * 8);
                    int z = (int) Math.floor(cz + (level.random.nextDouble() - 0.5) * 8);
                    BlockPos pos = Ground.groundAt(level, x, z, player.getBlockY());
                    if (pos != null && spawnOne(level, pos, true)) {
                        spawned++;
                        break;
                    }
                }
            }
        }
        return spawned;
    }

    public static boolean spawnOne(ServerLevel level, BlockPos pos, boolean persistent) {
        return spawnOne(level, pos, persistent, false);
    }

    public static boolean spawnOne(ServerLevel level, BlockPos pos, boolean persistent, boolean plainOnly) {
        boolean variants = !plainOnly
                && (!Settings.variantsNightOnly || com.example.zombietactics.variant.TacticsUtil.isNight(level));
        Zombie z = com.example.zombietactics.variant.ModEntities.randomType(level.random, variants,
                com.example.zombietactics.learning.Evolution.day(level)).create(level);
        if (z == null) {
            return false;
        }
        z.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, level.random.nextFloat() * 360.0F, 0.0F);
        z.addTag(ZombieTactics.TAG);
        z.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.COMMAND,
                new Zombie.ZombieGroupData(false, false));
        z.setBaby(false);
        if (persistent) {
            z.setPersistenceRequired();
        }
        return level.addFreshEntity(z);
    }

    public static int clear(ServerLevel level) {
        int n = 0;
        for (Zombie z : level.getEntities(net.minecraft.world.level.entity.EntityTypeTest.forClass(Zombie.class),
                e -> e.getTags().contains(ZombieTactics.TAG))) {
            z.discard();
            n++;
        }
        return n;
    }
}
