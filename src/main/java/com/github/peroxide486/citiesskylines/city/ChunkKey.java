package com.github.peroxide486.citiesskylines.city;

import org.bukkit.Location;

/**
 * 区块坐标的不可变键；打包为 long 后可直接作为区块归属索引的键。
 */
public record ChunkKey(int x, int z) {

    public static ChunkKey at(Location location) {
        return new ChunkKey(location.getBlockX() >> 4, location.getBlockZ() >> 4);
    }

    public static ChunkKey fromBlock(int blockX, int blockZ) {
        return new ChunkKey(blockX >> 4, blockZ >> 4);
    }

    public long packed() {
        return (((long) x) << 32) ^ (z & 0xFFFFFFFFL);
    }

    public static ChunkKey unpack(long packed) {
        return new ChunkKey((int) (packed >> 32), (int) packed);
    }

    public boolean isCardinalNeighbourOf(ChunkKey other) {
        int dx = Math.abs(x - other.x);
        int dz = Math.abs(z - other.z);
        return dx + dz == 1;
    }
}
