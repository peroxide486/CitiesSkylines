package com.github.peroxide486.citiesskylines.work;

import com.github.peroxide486.citiesskylines.city.Poi;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.BlockData;

import java.util.EnumSet;
import java.util.Set;

/**
 * 农夫的具体工作：一次只找并收获区域内最近的一株成熟作物，然后原地补种。
 * 扫描与破坏都在服务端主线程执行，且由调用方按间隔限流。
 */
public final class FarmHarvestBehavior {
    private static final Set<Material> CROPS = EnumSet.of(
            Material.WHEAT, Material.CARROTS, Material.POTATOES, Material.BEETROOTS, Material.NETHER_WART
    );

    public boolean harvestOne(World world, Poi farm) {
        Block nearest = null;
        BlockData replant = null;
        double nearestDistance = Double.MAX_VALUE;
        int radius = farm.radius();
        for (int dy = -2; dy <= 2; dy++) {
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (dx * dx + dz * dz > radius * radius) {
                        continue;
                    }
                    int x = farm.x() + dx;
                    int z = farm.z() + dz;
                    if (!world.isChunkLoaded(x >> 4, z >> 4)) {
                        continue;
                    }
                    Block block = world.getBlockAt(x, farm.y() + dy, z);
                    if (!CROPS.contains(block.getType())) {
                        continue;
                    }
                    BlockData data = block.getBlockData();
                    if (!(data instanceof Ageable ageable) || ageable.getAge() < ageable.getMaximumAge()) {
                        continue;
                    }
                    double distance = dx * dx + dz * dz + dy * dy * 0.25D;
                    if (distance < nearestDistance) {
                        nearestDistance = distance;
                        nearest = block;
                        BlockData young = data.clone();
                        ((Ageable) young).setAge(0);
                        replant = young;
                    }
                }
            }
        }
        if (nearest == null || replant == null) {
            return false;
        }
        nearest.breakNaturally();
        if (nearest.getType().isAir()) {
            nearest.setBlockData(replant, false);
        }
        return true;
    }
}
