package com.torrent4j.manager.event;

import lombok.Getter;

public class DhtNodeInvalidEvent extends Event {
    @Getter
    private final String ip;
    @Getter
    private final Integer port;
    @Getter
    private final byte[] nodeId;

    public DhtNodeInvalidEvent(byte[] nodeId, String ip, Integer port) {
        this.nodeId = nodeId;
        this.ip = ip;
        this.port = port;
    }

    @Override
    public TorrentEventType getEventType() {
        return TorrentEventType.DHT_NODE_INVALID;
    }
}
