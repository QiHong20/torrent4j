package com.torrent4j.manager.event;

import com.torrent4j.manager.Task;

public class TorrentCompletedEvent extends TorrentEvent {


    private final String message;

    public TorrentCompletedEvent(Task task, String message) {
        super(task);
        this.message = message;
    }

    @Override
    public TorrentEventType getEventType() {
        return TorrentEventType.TORRENT_COMPLETED;
    }


}
