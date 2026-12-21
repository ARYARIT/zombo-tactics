package com.example.zombietactics;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class Danger {
    private record Zone(Vec3 start, @Nullable Vec3 end, double radius, long until) {}

    private static final Map<Level, Map<Entity, Zone>> ZONES = new IdentityHashMap<>();

    private Danger() {}

    public static void blast(Entity owner, Vec3 center, double radius, int ticks) {
        put(owner, new Zone(center, null, radius, owner.level().getGameTime() + ticks));
    }

    public static void corridor(Entity owner, Vec3 from, Vec3 to, double radius, int ticks) {
        put(owner, new Zone(from, to, radius, owner.level().getGameTime() + ticks));
    }

    private static void put(Entity owner, Zone zone) {
        ZONES.computeIfAbsent(owner.level(), k -> new HashMap<>()).put(owner, zone);
    }

    public static void clear() {
        ZONES.clear();
    }

    @Nullable
    public static Vec3 escape(Entity z) {
        Map<Entity, Zone> map = ZONES.get(z.level());
        if (map == null || map.isEmpty()) {
            return null;
        }
        long now = z.level().getGameTime();
        map.values().removeIf(zone -> zone.until() <= now);
        Vec3 p = z.position();
        for (Map.Entry<Entity, Zone> e : map.entrySet()) {
            if (e.getKey() == z) {
                continue;
            }
            Zone zone = e.getValue();
            Vec3 near = zone.start();
            if (zone.end() != null) {
                Vec3 line = zone.end().subtract(zone.start());
                double len2 = line.x * line.x + line.z * line.z;
                double t = len2 < 1.0E-6 ? 0.0
                        : ((p.x - near.x) * line.x + (p.z - near.z) * line.z) / len2;
                if (t <= 0.0 || t >= 1.0) {
                    continue;
                }
                near = near.add(line.scale(t));
                if (near.y < p.y - 0.3 || near.y > p.y + z.getBbHeight() + 0.3) {
                    continue;
                }
            } else if (Math.abs(p.y - near.y) > zone.radius()) {
                continue;
            }
            Vec3 away = new Vec3(p.x - near.x, 0.0, p.z - near.z);
            double dist = away.length();
            if (dist >= zone.radius()) {
                continue;
            }
            if (dist < 1.0E-3) {
                Vec3 line = zone.end() == null ? new Vec3(1.0, 0.0, 0.0) : zone.end().subtract(zone.start());
                away = new Vec3(-line.z, 0.0, line.x);
            }
            Vec3 dir = away.normalize().scale(zone.radius() + 1.5);
            return new Vec3(near.x + dir.x, p.y, near.z + dir.z);
        }
        return null;
    }
}
