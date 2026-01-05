package com.torrent4j.model;

import lombok.Getter;

public class PeerInfo {

    @Getter
    private final String ip;
    @Getter
    private final int port;

    public PeerInfo(Peer peer) {

        this.ip = peer.getIp();
        this.port = peer.getPort();
    }
}
