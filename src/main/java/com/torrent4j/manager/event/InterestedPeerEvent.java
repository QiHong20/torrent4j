package com.torrent4j.manager.event;

import com.torrent4j.manager.Task;
import com.torrent4j.model.Peer;

/**
 *
 */
public class InterestedPeerEvent extends TorrentPeerEvent {


    public InterestedPeerEvent(Peer peer, Task task) {
        super(task, peer);
    }

    @Override
    public TorrentEventType getEventType() {
        return TorrentEventType.INTERESTED_PEER;
    }
}
