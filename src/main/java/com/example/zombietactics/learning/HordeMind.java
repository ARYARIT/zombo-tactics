package com.example.zombietactics.learning;

import com.example.zombietactics.Settings;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;

public final class HordeMind extends SavedData {
    private static final String NAME = "zombietactics_mind";
    public static final long GAIN_COOLDOWN = 3600L;
    public static final double GAIN_RATE = 0.035;

    public final Map<UUID, Profile> profiles = new LinkedHashMap<>();
    private int lastDecayDay = -1;
    @javax.annotation.Nullable
    private Traits traits;

    public Traits traits() {
        if (traits == null) {
            traits = new Traits(new java.util.Random().nextLong());
            setDirty();
        }
        return traits;
    }

    public HordeMind() {}

    public static HordeMind get(ServerLevel level) {
        ServerLevel overworld = level.getServer().overworld();
        return overworld.getDataStorage().computeIfAbsent(
                new SavedData.Factory<HordeMind>(HordeMind::new, HordeMind::load, null), NAME);
    }

    public static Profile profile(ServerLevel level, UUID id) {
        HordeMind m = get(level);
        Profile p = m.profiles.get(id);
        if (p == null) {
            p = new Profile(id);
            m.profiles.put(id, p);
        }
        m.setDirty();
        return p;
    }

    public static Profile profile(ServerLevel level, Player player) {
        Profile p = profile(level, player.getUUID());
        String n = player.getGameProfile().getName();
        if (!n.equals(p.name)) {
            p.name = n;
        }
        return p;
    }

    public static boolean gain(ServerLevel level, Profile p, Skill s, double strength, String why) {
        if (!Settings.learning) {
            return false;
        }
        long now = level.getGameTime();
        int i = s.ordinal();
        Traits t = Evolution.traits(level);
        if (now - p.lastGain[i] < GAIN_COOLDOWN * t.learnDelay(s)) {
            return false;
        }
        double cap = Evolution.skillCap(Evolution.day(level));
        double cur = p.skill[i];
        if (cur >= cap - 1.0E-4) {
            return false;
        }
        p.skill[i] = Math.min(cap, cur + GAIN_RATE * Settings.learningSpeed * t.learnRate(s) * Math.max(0.1, strength) * (1.0 - cur));
        p.lastGain[i] = now;
        p.lesson("день " + Evolution.day(level) + ": " + s.label + " -> " + Math.round(p.skill[i] * 100) + "% (" + why + ")");
        get(level).setDirty();
        return true;
    }

    public static void tick(ServerLevel level, long now) {
        if (level.dimension() != Level.OVERWORLD || now % 100 != 11) {
            return;
        }
        HordeMind m = get(level);
        int day = Evolution.realDay(level);
        if (m.lastDecayDay < 0) {
            m.lastDecayDay = day;
        }
        if (day > m.lastDecayDay) {
            m.lastDecayDay = day;
            for (Profile p : m.profiles.values()) {
                for (int i = 0; i < p.skill.length; i++) {
                    if (now - p.lastGain[i] > 72000L) {
                        p.skill[i] *= 0.98;
                    }
                }
            }
            m.setDirty();
        }
    }

    public static void resetAll(ServerLevel level) {
        HordeMind m = get(level);
        m.profiles.clear();
        m.traits = null;
        m.setDirty();
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (Profile p : profiles.values()) {
            list.add(p.save());
        }
        tag.put("profiles", list);
        tag.putInt("lastDecayDay", lastDecayDay);
        if (traits != null) {
            tag.putLong("traits", traits.seed);
        }
        return tag;
    }

    public static HordeMind load(CompoundTag tag, HolderLookup.Provider registries) {
        HordeMind m = new HordeMind();
        ListTag list = tag.getList("profiles", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            Profile p = Profile.load(list.getCompound(i));
            m.profiles.put(p.id, p);
        }
        if (tag.contains("traits")) {
            m.traits = new Traits(tag.getLong("traits"));
        }
        m.lastDecayDay = tag.contains("lastDecayDay") ? tag.getInt("lastDecayDay") : -1;
        return m;
    }
}
