package com.example.zombietactics;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

@EventBusSubscriber(modid = ZombieTactics.MODID)
public final class SpawnLimiter {
    private static final Map<ServerLevel, Map<EntityType<?>, Integer>> COUNTS = new IdentityHashMap<>();
    private static final Map<ServerLevel, Long> COUNTED_AT = new IdentityHashMap<>();

    private SpawnLimiter() {}

    @SubscribeEvent
    public static void onFinalizeSpawn(FinalizeSpawnEvent event) {
        Mob mob = event.getEntity();
        if (event.getSpawnType() != MobSpawnType.NATURAL || mob.getType().getCategory() != MobCategory.MONSTER
                || !(mob.level() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD
                || mob.getTags().contains(ZombieTactics.TAG)) {
            return;
        }
        EntityType<?> type = mob.getType();
        if (type == EntityType.ZOMBIE || type == EntityType.HUSK || type == EntityType.DROWNED) {
            return;
        }
        Map<EntityType<?>, Integer> counts = counts(level);
        int cap = (type == EntityType.WITCH ? Settings.witchCap : Settings.otherMonsterCap)
                * Math.max(1, level.players().size());
        if (counts.getOrDefault(type, 0) >= cap || level.random.nextDouble() >= Settings.otherMonsterChance) {
            event.setSpawnCancelled(true);
            return;
        }
        counts.merge(type, 1, Integer::sum);
    }

    private static Map<EntityType<?>, Integer> counts(ServerLevel level) {
        long now = level.getGameTime();
        Long at = COUNTED_AT.get(level);
        if (at == null || now - at >= 20) {
            Map<EntityType<?>, Integer> fresh = new HashMap<>();
            for (Mob m : level.getEntities(EntityTypeTest.forClass(Mob.class),
                    m -> m.isAlive() && m.getType().getCategory() == MobCategory.MONSTER)) {
                fresh.merge(m.getType(), 1, Integer::sum);
            }
            COUNTS.put(level, fresh);
            COUNTED_AT.put(level, now);
        }
        return COUNTS.get(level);
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        COUNTS.clear();
        COUNTED_AT.clear();
    }
}
