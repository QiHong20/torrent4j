package com.torrent4j.server.message;

import com.torrent4j.utils.bencode.BEncodeElement;
import lombok.Getter;

import java.net.InetSocketAddress;

public class DhtMessage {
    @Getter
    private final BEncodeElement data;
    @Getter
    private final InetSocketAddress sender;

    public DhtMessage(BEncodeElement decode, InetSocketAddress sender) {
        this.data = decode;
        this.sender = sender;
    }
}
