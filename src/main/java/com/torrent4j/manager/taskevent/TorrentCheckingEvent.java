package com.torrent4j.manager.taskevent;


import com.torrent4j.manager.Task;

public class TorrentCheckingEvent extends TorrentEventData {




    public TorrentCheckingEvent(Task task) {
        super(task);

    }

    @Override
    public TorrentEventType getEventType() {
        return TorrentEventType.TORRENT_CHECKING;
    }
}
