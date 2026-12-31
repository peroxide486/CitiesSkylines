package com.github.peroxide486.citiesskylines.city;

/**
 * 居民当前的宏观活动。它由工作调度根据“时间 + 是否到达目的地”推导，不直接持久化。
 */
public enum CitizenActivity {
    IDLE,
    GOING_TO_WORK,
    WORKING,
    GOING_HOME,
    RESTING
}
