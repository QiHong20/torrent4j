package com.torrent4j.manager.event;

import com.torrent4j.manager.Task;
import com.torrent4j.model.Peer;
import com.torrent4j.model.PeerInfo;

public abstract class TorrentPeerEvent extends TorrentEvent {
    private final Peer peer;

    public TorrentPeerEvent(Task task, Peer peer) {
        super(task);
        this.peer = peer;
    }

    public String endpoint() {
        return peer.getIpPort();
    }

    public PeerInfo getPeer() {
        return new PeerInfo(peer);
    }


}
