package com.example.zombietactics;

public enum Tactic {
    SWARM("ТОЛПА"),
    FLANK("ФЛАНГ"),
    ENCIRCLE("ОКРУЖЕНИЕ"),
    AMBUSH("ЗАСАДА");

    public final String label;

    Tactic(String label) {
        this.label = label;
    }

    @javax.annotation.Nullable
    public static Tactic byName(String name) {
        for (Tactic t : values()) {
            if (t.name().equalsIgnoreCase(name)) {
                return t;
            }
        }
        return null;
    }
}
