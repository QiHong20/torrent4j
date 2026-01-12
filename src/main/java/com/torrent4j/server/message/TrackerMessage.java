package com.torrent4j.server.message;

import lombok.Getter;

import java.net.InetSocketAddress;


public class TrackerMessage {
    @Getter
    private final byte[] data;
    @Getter
    private final InetSocketAddress sender;


    public TrackerMessage(byte[] data, InetSocketAddress sender) {
        this.data = data;
        this.sender = sender;
    }
}
