package com.torrent4j.manager.event;

import com.torrent4j.dht.model.Peer;
import com.torrent4j.manager.Task;

public abstract class TorrentPeerEvent extends TorrentEvent {
    private final Peer peer;

    public TorrentPeerEvent(Task task, Peer peer) {
        super(task);
        this.peer = peer;
    }

    public String endpoint() {
        return peer.getIpPort();
    }

}
