package com.torrent4j.manager.event;

import com.torrent4j.dht.model.Peer;
import com.torrent4j.manager.Task;
import lombok.Getter;


public class PeerHandshakeSuccessEvent extends TorrentPeerEvent {
    @Getter
    private final Long connectTimestamp; // 连接建立时间戳

    @Getter
    private final Peer peer;

    public PeerHandshakeSuccessEvent(Peer peer, Task task) {
        super(task, peer);
        this.peer = peer;
        this.connectTimestamp = System.currentTimeMillis();
    }

    @Override
    public TorrentEventType getEventType() {
        return TorrentEventType.PEER_CONNECT;
    }
}
