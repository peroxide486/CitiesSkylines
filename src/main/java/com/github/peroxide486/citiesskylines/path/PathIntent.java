package com.github.peroxide486.citiesskylines.path;

/**
 * 移动意图决定失败时的兜底策略；工作与回家允许归位，避免市民永久卡死。
 */
public enum PathIntent {
    WORK(true),
    RETURN_HOME(true);

    private final boolean teleportFallback;

    PathIntent(boolean teleportFallback) {
        this.teleportFallback = teleportFallback;
    }

    public boolean allowsTeleportFallback() {
        return teleportFallback;
    }
}
