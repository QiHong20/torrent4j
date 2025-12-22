package com.torrent4j.enums;

// 握手状态枚举
public enum MseHandshakeState {
    INIT, // 初始化
    WAITING_FOR_PUBLIC_KEY, // 等待公钥
    PUBLIC_KEY_EXCHANGED, // 公钥交换完成(客户端)
    HANDSHAKE_COMPLETED, // 握手成功
    HANDSHAKE_FAILED // 握手失败
}
