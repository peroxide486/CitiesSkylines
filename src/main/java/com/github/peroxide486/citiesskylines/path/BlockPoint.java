package com.github.peroxide486.citiesskylines.path;

/**
 * 路径计算使用的方块坐标（脚方块，y 为 NPC 脚所在格）。
 */
public record BlockPoint(int x, int y, int z) {

    public double centerX() {
        return x + 0.5D;
    }

    public double centerZ() {
        return z + 0.5D;
    }
}
