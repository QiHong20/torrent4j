package com.torrent4j.utp.model;

import lombok.Getter;

import java.net.InetSocketAddress;

/**
 * utp 协议，完整的数据（拼装后的数据）再netty中流转至业务层
 */
public class UtpPeerMessage {
    // 消息来源地址
    @Getter
    private final InetSocketAddress sender;
    // 消息类型（UTP 数据 / 普通 UDP 数据）
    // 消息体（完整业务数据）
    @Getter
    private final byte[] data;
    // 关联的 UTP 连接（UTP 消息专用）
    @Getter
    private final UtpConnection utpConn;


    private UtpPeerMessage(InetSocketAddress sender, byte[] data, UtpConnection utpConn) {
        this.sender = sender;
        this.data = data;
        this.utpConn = utpConn;
    }


}
