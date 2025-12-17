package com.torrent4j.manager.taskevent;

import com.torrent4j.dht.model.Peer;
import com.torrent4j.manager.Task;
import lombok.Getter;


public class PeerMetadataHandshakeSuccessEvent extends TorrentEventData {
    @Getter
    private final Long connectTimestamp; // 连接建立时间戳

    @Getter
    private final Peer peer;

    public PeerMetadataHandshakeSuccessEvent(Peer peer, Task task) {
        super(task);
        this.peer = peer;
        this.connectTimestamp = System.currentTimeMillis();
    }

    @Override
    public TorrentEventType getEventType() {
        return TorrentEventType.METADATA_HANDSHAKE_SUCCEEDED;
    }
}
