package com.torrent4j.server.message;

import com.torrent4j.utils.bencode.BEncodeElement;
import lombok.Getter;

import java.net.InetSocketAddress;

/**
 * 用于DHT发送消息 的消息
 */
public class DhtSendMessage {
    @Getter
    private final BEncodeElement data;
    @Getter
    private final InetSocketAddress sender;

    public DhtSendMessage(BEncodeElement decode, InetSocketAddress sender) {
        this.data = decode;
        this.sender = sender;
    }
}
