package com.torrent4j.manager.event;

import com.torrent4j.manager.Task;
import com.torrent4j.model.Peer;

/**
 *
 */
public class UninterestedPeerEvent extends TorrentPeerEvent {


    public UninterestedPeerEvent(Peer peer, Task task) {
        super(task, peer);
    }

    @Override
    public TorrentEventType getEventType() {
        return TorrentEventType.UNINTERESTED_PEER;
    }
}
