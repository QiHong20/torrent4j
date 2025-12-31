package com.torrent4j.manager.event;

import com.torrent4j.manager.Task;

public class TorrentPausedEvent extends TorrentEvent {

    public TorrentPausedEvent(Task task) {
        super(task);
    }

    @Override
    public TorrentEventType getEventType() {
        return TorrentEventType.TORRENT_PAUSED;
    }


}
