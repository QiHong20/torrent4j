package com.torrent4j.manager.event;

import lombok.Getter;

public class DhtGetPeerEvent extends Event {

    @Getter
    private final byte[] infoHash;
    @Getter
    private final String ip;
    @Getter
    private final Integer port;

    public DhtGetPeerEvent(byte[] infoHash, String ip, Integer port) {
        this.ip = ip;
        this.port = port;
        this.infoHash = infoHash;
    }

    @Override
    public TorrentEventType getEventType() {
        return TorrentEventType.DHT_FIND_NODE;
    }
}
