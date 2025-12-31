package com.torrent4j.manager.event;

import com.torrent4j.manager.Task;

public class TorrentAddEvent extends TorrentEvent {

    public TorrentAddEvent(Task task) {
        super(task);
    }

    @Override
    public TorrentEventType getEventType() {
        return TorrentEventType.TORRENT_ADDED;
    }


}
