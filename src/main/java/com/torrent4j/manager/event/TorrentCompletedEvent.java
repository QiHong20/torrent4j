package com.torrent4j.manager.event;

import com.torrent4j.manager.Task;

public class TorrentCompletedEvent extends TorrentEvent {

    public TorrentCompletedEvent(Task task) {
        super(task);
    }

    @Override
    public TorrentEventType getEventType() {
        return TorrentEventType.TORRENT_COMPLETED;
    }


}
