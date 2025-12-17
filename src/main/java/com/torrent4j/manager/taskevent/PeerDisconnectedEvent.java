package com.torrent4j.manager.taskevent;

import com.torrent4j.dht.model.Peer;
import com.torrent4j.manager.Task;
import lombok.Getter;

/**
 * Peer断开连接事件（与Peer的连接中断时触发）
 */
public class PeerDisconnectedEvent extends TorrentEventData {


    @Getter
    private final Peer peer;

    public PeerDisconnectedEvent(Peer peer, Task task) {
        super(task);
        this.peer = peer;
    }

    @Override
    public TorrentEventType getEventType() {
        return TorrentEventType.PEER_DISCONNECTED;
    }
}
