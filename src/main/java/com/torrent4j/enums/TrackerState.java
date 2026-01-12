package com.torrent4j.enums;

public enum TrackerState {
    /**
     * 状态未知
     */
    UNKNOWN,
    /**
     * 正在连接
     */
    CONNECTING,
    /**
     * 已连接
     */
    CONNECTED,
    /**
     * 无法连接
     */
    CANNOT_CONNECT
}
