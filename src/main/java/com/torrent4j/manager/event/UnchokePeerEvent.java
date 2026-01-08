package com.torrent4j.manager.event;

import com.torrent4j.manager.Task;
import com.torrent4j.model.Peer;

/**
 *
 */
public class UnchokePeerEvent extends TorrentPeerEvent {


    public UnchokePeerEvent(Peer peer, Task task) {
        super(task, peer);
    }

    @Override
    public TorrentEventType getEventType() {
        return TorrentEventType.UNCHOKED_PEER;
    }
}
