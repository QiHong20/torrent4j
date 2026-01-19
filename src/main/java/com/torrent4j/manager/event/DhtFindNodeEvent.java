package com.torrent4j.manager.event;

import lombok.Getter;

public class DhtFindNodeEvent extends Event {
    @Getter
    private final String ip;
    @Getter
    private final Integer port;

    public DhtFindNodeEvent(String ip, Integer port) {
        this.ip = ip;
        this.port = port;
    }

    @Override
    public TorrentEventType getEventType() {
        return TorrentEventType.DHT_FIND_NODE;
    }
}
