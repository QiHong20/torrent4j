package com.torrent4j.manager.event;

import com.torrent4j.manager.Task;

public class TorrentStartedEvent extends TorrentEvent {

    public TorrentStartedEvent(Task task) {
        super(task);
    }

    @Override
    public TorrentEventType getEventType() {
        return TorrentEventType.TORRENT_STARTED;
    }


}
