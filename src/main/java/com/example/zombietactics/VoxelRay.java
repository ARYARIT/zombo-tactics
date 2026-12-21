package com.example.zombietactics;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;

final class VoxelRay {
    @FunctionalInterface
    interface Cost {
        double of(Level level, BlockPos pos, BlockState state);
    }

    private VoxelRay() {}

    static double sum(Level level, Vec3 from, Vec3 to, Cost cost, double limit, double unloaded) {
        double dx = to.x - from.x;
        double dy = to.y - from.y;
        double dz = to.z - from.z;
        int x = Mth.floor(from.x);
        int y = Mth.floor(from.y);
        int z = Mth.floor(from.z);
        int endX = Mth.floor(to.x);
        int endY = Mth.floor(to.y);
        int endZ = Mth.floor(to.z);
        int stepX = (int) Math.signum(dx);
        int stepY = (int) Math.signum(dy);
        int stepZ = (int) Math.signum(dz);
        double deltaX = stepX == 0 ? Double.POSITIVE_INFINITY : Math.abs(1.0 / dx);
        double deltaY = stepY == 0 ? Double.POSITIVE_INFINITY : Math.abs(1.0 / dy);
        double deltaZ = stepZ == 0 ? Double.POSITIVE_INFINITY : Math.abs(1.0 / dz);
        double nextX = stepX == 0 ? Double.POSITIVE_INFINITY : deltaX * (stepX > 0 ? x + 1 - from.x : from.x - x);
        double nextY = stepY == 0 ? Double.POSITIVE_INFINITY : deltaY * (stepY > 0 ? y + 1 - from.y : from.y - y);
        double nextZ = stepZ == 0 ? Double.POSITIVE_INFINITY : deltaZ * (stepZ > 0 ? z + 1 - from.z : from.z - z);
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        LevelChunk chunk = null;
        double total = 0.0;
        while (true) {
            if (nextX < nextY && nextX < nextZ) {
                if (nextX >= 1.0) {
                    break;
                }
                x += stepX;
                nextX += deltaX;
            } else if (nextY < nextZ) {
                if (nextY >= 1.0) {
                    break;
                }
                y += stepY;
                nextY += deltaY;
            } else {
                if (nextZ >= 1.0) {
                    break;
                }
                z += stepZ;
                nextZ += deltaZ;
            }
            if (x == endX && y == endY && z == endZ) {
                break;
            }
            if (chunk == null || chunk.getPos().x != x >> 4 || chunk.getPos().z != z >> 4) {
                chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
                if (chunk == null) {
                    return unloaded;
                }
            }
            cursor.set(x, y, z);
            total += cost.of(level, cursor, chunk.getBlockState(cursor));
            if (total >= limit) {
                return limit;
            }
        }
        return total;
    }
}
