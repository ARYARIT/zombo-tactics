package com.example.zombietactics;

import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

public final class Ground {
    private Ground() {}

    @Nullable
    public static BlockPos groundAt(Level level, int x, int z, int yHint) {
        LevelChunk chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
        if (chunk == null) {
            return null;
        }
        int minY = Math.max(level.getMinBuildHeight() + 1, yHint - 12);
        int maxY = Math.min(level.getMaxBuildHeight() - 3, yHint + 6);
        if (maxY < minY) {
            return null;
        }
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos(x, maxY + 1, z);
        boolean headFree = chunk.getBlockState(m).getCollisionShape(level, m).isEmpty();
        m.setY(maxY);
        BlockState state = chunk.getBlockState(m);
        boolean empty = state.getCollisionShape(level, m).isEmpty();
        for (int y = maxY; y >= minY; y--) {
            boolean feetFree = empty && state.getFluidState().isEmpty();
            boolean feetEmpty = empty;
            m.setY(y - 1);
            state = chunk.getBlockState(m);
            empty = state.getCollisionShape(level, m).isEmpty();
            if (!empty && state.getFluidState().isEmpty() && feetFree && headFree) {
                return new BlockPos(x, y, z);
            }
            headFree = feetEmpty;
        }
        return null;
    }
}
