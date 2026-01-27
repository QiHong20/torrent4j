package com.torrent4j.manager.event;

import com.torrent4j.manager.Task;
import com.torrent4j.model.Peer;

/**
 * Peer断开连接事件（与Peer的连接中断时触发）
 */
public class TorrentPeerDisconnectedEvent extends TorrentPeerEvent {


    public TorrentPeerDisconnectedEvent(Peer peer, Task task) {
        super(task, peer);
    }

    @Override
    public TorrentEventType getEventType() {
        return TorrentEventType.PEER_DISCONNECTED;
    }
}
