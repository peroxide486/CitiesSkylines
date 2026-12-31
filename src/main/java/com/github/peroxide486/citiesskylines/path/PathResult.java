package com.github.peroxide486.citiesskylines.path;

import java.util.List;

/**
 * 不可变的寻路结果。失败原因保留为稳定短码，方便日志和后续诊断命令使用。
 */
public record PathResult(boolean success, List<BlockPoint> waypoints, String failureReason, int expandedNodes) {

    public PathResult {
        waypoints = List.copyOf(waypoints);
    }

    public static PathResult success(List<BlockPoint> waypoints, int expandedNodes) {
        return new PathResult(true, waypoints, "", expandedNodes);
    }

    public static PathResult failure(String reason, int expandedNodes) {
        return new PathResult(false, List.of(), reason == null ? "unknown" : reason, expandedNodes);
    }
}
