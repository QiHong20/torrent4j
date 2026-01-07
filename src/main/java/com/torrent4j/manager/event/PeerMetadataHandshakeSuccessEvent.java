package com.torrent4j.manager.event;

import com.torrent4j.manager.Task;
import com.torrent4j.model.Peer;
import lombok.Getter;


public class PeerMetadataHandshakeSuccessEvent extends TorrentPeerEvent {
    @Getter
    private final Long connectTimestamp; // 连接建立时间戳


    public PeerMetadataHandshakeSuccessEvent(Peer peer, Task task) {
        super(task, peer);
        this.connectTimestamp = System.currentTimeMillis();
    }

    @Override
    public TorrentEventType getEventType() {
        return TorrentEventType.PEER_METADATA_HANDSHAKE_SUCCEEDED;
    }
}
