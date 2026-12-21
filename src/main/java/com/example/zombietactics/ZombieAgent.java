package com.example.zombietactics;

import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

public class ZombieAgent {
    public enum Role {
        IDLE("-"), RALLY("СБОР"), FRONT("ФРОНТ"), FLANKER("ФЛАНГ"), RING("КОЛЬЦО"), RETREAT("ОТХОД"), ASSAULT("АТАКА"),
        SEARCH("ПОИСК"), PATROL("ПАТРУЛЬ");

        public final String label;

        Role(String label) {
            this.label = label;
        }
    }

    public enum Alert {
        CALM("-"), SUSPICIOUS("НАСТОРОЖЕН"), INVESTIGATE("ПРОВЕРКА"), COMBAT("БОЙ");

        public final String label;

        Alert(String label) {
            this.label = label;
        }
    }

    public enum StackRole {
        NONE, BUILDER, QUEUE, CLIMBER
    }

    public final Zombie zombie;
    public Squad squad;
    public Role role = Role.IDLE;
    @Nullable
    public BlockPos waypoint;
    public boolean inPlace;
    public boolean waypointHidden;

    public double awareness;
    public double lastVisibility;
    public long heardTick = -100000;

    public Alert alert = Alert.CALM;
    @Nullable
    public Player glimpse;
    @Nullable
    public Vec3 suspectPos;
    public long suspectTick = -100000;
    public long reactionDue = -1;
    public long confirmedTick = -100000;
    public int quietCount;
    public long lastQuietTick = -100000;
    public long quietStart = -100000;
    public boolean lookAround;
    public long lastNoiseId;

    @Nullable
    public com.example.zombietactics.learning.Stacking.Job stackJob;
    public StackRole stackRole = StackRole.NONE;
    @Nullable
    public Vec3 stackCell;
    public boolean perched;
    public long stackCooldown;
    public long stunUntil;
    public long pyramidFallUntil;
    public int stuck;
    public long nextVoice;
    @Nullable
    public Vec3 lastSample;

    public ZombieAgent(Zombie zombie) {
        this.zombie = zombie;
    }

    public boolean alive() {
        return zombie.isAlive() && !zombie.isRemoved();
    }

    public boolean recentlyHurt() {
        return zombie.getLastHurtByMob() != null && zombie.tickCount - zombie.getLastHurtByMobTimestamp() < 60;
    }

    public boolean alerted(long now) {
        return awareness >= 0.25 || now - suspectTick < 100 || now - heardTick < 100;
    }

    public void order(Role role, @Nullable BlockPos waypoint, boolean hidden) {
        this.role = role;
        this.waypoint = waypoint;
        this.waypointHidden = hidden;
    }
}
