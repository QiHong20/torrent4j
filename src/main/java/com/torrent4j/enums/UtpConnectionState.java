package com.torrent4j.enums;

/**
 * 连接状态
 */
public enum UtpConnectionState {
    /**
     * 未连接
     */
    CONNECTING,
    /**
     * 已发送syn
     */
    CS_SYN_SENT,
    /**
     * 接收syn
     */
    CS_SYN_RECV,
    /**
     * 已连接
     */
    CS_CONNECTED
}
