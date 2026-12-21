package com.example.zombietactics.sound;

import com.example.zombietactics.ZombieTactics;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, ZombieTactics.MODID);

    public enum Tone {
        NEAR(""),
        FAR("_far"),
        DISTANT("_distant"),
        MUFFLED("_muffled"),
        CAVE("_cave"),
        CAVE_FAR("_cave_far");

        public final String suffix;

        Tone(String suffix) {
            this.suffix = suffix;
        }
    }

    public static final class Voice {
        public final String name;
        public final double range;
        private final Map<Tone, DeferredHolder<SoundEvent, SoundEvent>> events = new EnumMap<>(Tone.class);

        private Voice(String name, double range) {
            this.name = name;
            this.range = range;
            for (Tone t : Tone.values()) {
                events.put(t, reg(name + t.suffix));
            }
        }

        public Holder<SoundEvent> tone(Tone t) {
            return events.get(t);
        }

        public SoundEvent near() {
            return events.get(Tone.NEAR).get();
        }
    }

    public static final Voice ZOMBIE = new Voice("zombie", 32.0);
    public static final Voice ARCHER = new Voice("archer", 32.0);
    public static final Voice BOMBER = new Voice("bomber", 32.0);
    public static final Voice CLIMBER = new Voice("climber", 32.0);
    public static final Voice SUICIDE = new Voice("suicide", 32.0);
    public static final Voice COMBAT = new Voice("combat", 40.0);
    public static final Voice SEARCH = new Voice("search", 20.0);
    public static final Voice SUICIDE_CHARGE = new Voice("suicide_charge", 32.0);
    public static final Voice BOMBER_FUSE = new Voice("bomber_fuse", 24.0);
    public static final Voice BOMBER_THROW = new Voice("bomber_throw", 24.0);

    private ModSounds() {}

    private static DeferredHolder<SoundEvent, SoundEvent> reg(String name) {
        return SOUNDS.register(name,
                () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(ZombieTactics.MODID, name)));
    }
}
