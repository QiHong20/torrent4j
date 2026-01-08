package com.torrent4j.manager.event;

import com.torrent4j.manager.Task;
import com.torrent4j.model.Peer;

/**
 *
 */
public class PeerUninterestedEvent extends TorrentPeerEvent {


    public PeerUninterestedEvent(Peer peer, Task task) {
        super(task, peer);
    }

    @Override
    public TorrentEventType getEventType() {
        return TorrentEventType.PEER_UNINTERESTED;
    }
}
