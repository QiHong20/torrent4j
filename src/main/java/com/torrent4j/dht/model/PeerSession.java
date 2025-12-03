package com.torrent4j.dht.model;

import lombok.Getter;

public class PeerSession {
    @Getter
    private final Peer peer;

    public PeerSession(Peer peer) {
        this.peer = peer;
    }
}
