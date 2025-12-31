package com.torrent4j.manager.event;

import com.torrent4j.manager.Task;

public class TorrentSeedingEvent extends TorrentEvent {

    public TorrentSeedingEvent(Task task) {
        super(task);
    }

    @Override
    public TorrentEventType getEventType() {
        return TorrentEventType.TORRENT_SEEDING;
    }


}
