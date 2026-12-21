package com.example.zombietactics.learning;

import com.example.zombietactics.Tactic;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.phys.Vec3;

public final class Profile {
    public static final class Exit {
        public BlockPos pos;
        public double conf;
        public long seen;
        public boolean open;

        Exit(BlockPos pos, double conf, long seen, boolean open) {
            this.pos = pos;
            this.conf = conf;
            this.seen = seen;
            this.open = open;
        }
    }

    private static final int MAX_MARKS = 6000;

    public final UUID id;
    public String name = "?";
    public final double[] skill = new double[Skill.values().length];
    public final long[] lastGain = new long[Skill.values().length];
    public double coordination;
    public int raids;
    public int kills;
    public long lastRaidTick = -1_000_000L;
    public final Map<Tactic, double[]> tactics = new EnumMap<>(Tactic.class);
    @Nullable
    public Tactic lastTactic;
    @Nullable
    public BlockPos base;
    public double baseConf;
    public final List<Exit> exits = new ArrayList<>();
    public final LinkedHashSet<Long> placed = new LinkedHashSet<>();
    public final LinkedHashSet<Long> dug = new LinkedHashSet<>();
    public final ArrayDeque<String> lessons = new ArrayDeque<>();
    @Nullable
    public Vec3 lastSightPos;
    public long lastSightTick = -100000;
    public boolean lastIndoors;

    public Profile(UUID id) {
        this.id = id;
    }

    public double skill(Skill s) {
        return skill[s.ordinal()];
    }

    public void lesson(String text) {
        lessons.addLast(text);
        while (lessons.size() > 12) {
            lessons.removeFirst();
        }
    }

    public static void mark(LinkedHashSet<Long> set, BlockPos pos) {
        long key = pos.asLong();
        set.remove(key);
        set.add(key);
        if (set.size() > MAX_MARKS) {
            java.util.Iterator<Long> it = set.iterator();
            it.next();
            it.remove();
        }
    }

    public boolean playerWorkNear(BlockPos pos, int r) {
        for (int dx = -r; dx <= r; dx++) {
            for (int dy = -r; dy <= r; dy++) {
                for (int dz = -r; dz <= r; dz++) {
                    long k = pos.offset(dx, dy, dz).asLong();
                    if (placed.contains(k) || dug.contains(k)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    public void noteBase(BlockPos pos) {
        if (base == null) {
            base = pos;
            baseConf = 0.2;
            return;
        }
        if (base.distSqr(pos) < 14.0 * 14.0) {
            base = new BlockPos((int) Math.round(base.getX() * 0.8 + pos.getX() * 0.2),
                    (int) Math.round(base.getY() * 0.8 + pos.getY() * 0.2),
                    (int) Math.round(base.getZ() * 0.8 + pos.getZ() * 0.2));
            baseConf = Math.min(1.0, baseConf + 0.04);
        } else {
            baseConf -= 0.05;
            if (baseConf <= 0.0) {
                base = pos;
                baseConf = 0.2;
            }
        }
    }

    public boolean noteExit(BlockPos door, long now, double boost) {
        return noteExit(door, now, boost, false);
    }

    public boolean noteExit(BlockPos door, long now, double boost, boolean open) {
        for (Exit e : exits) {
            if (e.pos.equals(door)) {
                if (now - e.seen > 600) {
                    e.conf = Math.min(1.0, e.conf + boost);
                    e.seen = now;
                }
                return false;
            }
        }
        exits.add(new Exit(door, Math.min(1.0, 0.15 + boost), now, open));
        if (exits.size() > 12) {
            exits.remove(0);
        }
        return true;
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putUUID("id", id);
        t.putString("name", name);
        for (Skill s : Skill.values()) {
            t.putDouble("s_" + s.name(), skill[s.ordinal()]);
            t.putLong("g_" + s.name(), lastGain[s.ordinal()]);
        }
        t.putDouble("coord", coordination);
        t.putInt("raids", raids);
        t.putInt("kills", kills);
        t.putLong("lastRaid", lastRaidTick);
        CompoundTag tc = new CompoundTag();
        for (Map.Entry<Tactic, double[]> e : tactics.entrySet()) {
            tc.putDouble(e.getKey().name() + "_n", e.getValue()[0]);
            tc.putDouble(e.getKey().name() + "_r", e.getValue()[1]);
        }
        t.put("tactics", tc);
        if (lastTactic != null) {
            t.putString("lastTactic", lastTactic.name());
        }
        if (base != null) {
            t.putLong("base", base.asLong());
            t.putDouble("baseConf", baseConf);
        }
        ListTag ex = new ListTag();
        for (Exit e : exits) {
            CompoundTag c = new CompoundTag();
            c.putLong("p", e.pos.asLong());
            c.putDouble("c", e.conf);
            c.putLong("t", e.seen);
            c.putBoolean("o", e.open);
            ex.add(c);
        }
        t.put("exits", ex);
        t.putLongArray("placed", placed.stream().mapToLong(Long::longValue).toArray());
        t.putLongArray("dug", dug.stream().mapToLong(Long::longValue).toArray());
        ListTag ls = new ListTag();
        for (String s : lessons) {
            ls.add(net.minecraft.nbt.StringTag.valueOf(s));
        }
        t.put("lessons", ls);
        return t;
    }

    public static Profile load(CompoundTag t) {
        Profile p = new Profile(t.getUUID("id"));
        p.name = t.getString("name");
        for (Skill s : Skill.values()) {
            p.skill[s.ordinal()] = t.getDouble("s_" + s.name());
            p.lastGain[s.ordinal()] = t.getLong("g_" + s.name());
        }
        p.coordination = t.getDouble("coord");
        p.raids = t.getInt("raids");
        p.kills = t.getInt("kills");
        p.lastRaidTick = t.contains("lastRaid") ? t.getLong("lastRaid") : -1_000_000L;
        CompoundTag tc = t.getCompound("tactics");
        for (Tactic tac : Tactic.values()) {
            if (tc.contains(tac.name() + "_n")) {
                p.tactics.put(tac, new double[] {tc.getDouble(tac.name() + "_n"), tc.getDouble(tac.name() + "_r")});
            }
        }
        if (t.contains("lastTactic")) {
            p.lastTactic = Tactic.byName(t.getString("lastTactic"));
        }
        if (t.contains("base")) {
            p.base = BlockPos.of(t.getLong("base"));
            p.baseConf = t.getDouble("baseConf");
        }
        ListTag ex = t.getList("exits", Tag.TAG_COMPOUND);
        for (int i = 0; i < ex.size(); i++) {
            CompoundTag c = ex.getCompound(i);
            p.exits.add(new Exit(BlockPos.of(c.getLong("p")), c.getDouble("c"), c.getLong("t"), c.getBoolean("o")));
        }
        for (long l : t.getLongArray("placed")) {
            p.placed.add(l);
        }
        for (long l : t.getLongArray("dug")) {
            p.dug.add(l);
        }
        ListTag ls = t.getList("lessons", Tag.TAG_STRING);
        for (int i = 0; i < ls.size(); i++) {
            p.lessons.addLast(ls.getString(i));
        }
        return p;
    }
}
