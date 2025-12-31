package com.torrent4j.manager.event;

import com.torrent4j.manager.Task;

public class TorrentResumedEvent extends TorrentEvent {

    public TorrentResumedEvent(Task task) {
        super(task);
    }

    @Override
    public TorrentEventType getEventType() {
        return TorrentEventType.TORRENT_RESUMED;
    }


}
