package com.example.zombietactics.learning;

public enum Skill {
    TOWER("столбы и башни"),
    BARRICADE("стены и баррикады"),
    MOAT("рвы и ямы"),
    LURE("приманки"),
    COVER_FIRE("стрельба из укрытия"),
    BACKDOOR("потайные ходы");

    public final String label;

    Skill(String label) {
        this.label = label;
    }

    public static Skill byName(String name) {
        for (Skill s : values()) {
            if (s.name().equalsIgnoreCase(name)) {
                return s;
            }
        }
        return null;
    }
}
