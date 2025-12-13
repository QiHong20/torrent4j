package com.torrent4j.server.message;

import com.torrent4j.utils.bencode.BEncodeElement;
import lombok.Getter;

import java.net.InetSocketAddress;

/**
 * dht接收到的消息
 */
public class DhtReceivedMessage {
    @Getter
    private final BEncodeElement data;
    @Getter
    private final InetSocketAddress sender;

    public DhtReceivedMessage(BEncodeElement decode, InetSocketAddress sender) {
        this.data = decode;
        this.sender = sender;
    }
}
