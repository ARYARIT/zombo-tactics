package com.example.zombietactics.variant;

import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;

public enum ClimbSurface {
    LADDER(1.30D, 0.0D),
    SOFT(1.05D, 0.0D),
    WOOD(1.00D, 0.0D),
    LEAVES(0.85D, 0.0D),
    STONE(0.70D, 0.0D),
    METAL(0.50D, 0.03D),
    GLASS(0.40D, 0.09D),
    ICE(0.35D, 0.12D);

    public final double speed;
    public final double slip;

    ClimbSurface(double speed, double slip) {
        this.speed = speed;
        this.slip = slip;
    }

    public boolean slippery() {
        return slip > 0.05D;
    }

    public static ClimbSurface of(BlockState s) {
        if (s.is(BlockTags.CLIMBABLE)) {
            return LADDER;
        }
        if (s.is(BlockTags.ICE)) {
            return ICE;
        }
        if (s.is(BlockTags.LEAVES)) {
            return LEAVES;
        }
        SoundType sound = s.getSoundType();
        if (sound == SoundType.GLASS) {
            return GLASS;
        }
        if (sound == SoundType.METAL || sound == SoundType.COPPER || sound == SoundType.NETHERITE_BLOCK
                || sound == SoundType.ANVIL) {
            return METAL;
        }
        if (sound == SoundType.WOOD || sound == SoundType.BAMBOO_WOOD || sound == SoundType.CHERRY_WOOD
                || sound == SoundType.NETHER_WOOD || sound == SoundType.BAMBOO) {
            return WOOD;
        }
        if (sound == SoundType.GRASS || sound == SoundType.GRAVEL || sound == SoundType.SAND
                || sound == SoundType.WOOL || sound == SoundType.MOSS || sound == SoundType.ROOTED_DIRT
                || sound == SoundType.MUD || sound == SoundType.SNOW || sound == SoundType.SOUL_SAND
                || sound == SoundType.SOUL_SOIL || sound == SoundType.HONEY_BLOCK || sound == SoundType.SLIME_BLOCK) {
            return SOFT;
        }
        return STONE;
    }
}
