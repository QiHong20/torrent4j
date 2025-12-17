package com.torrent4j.manager.taskevent;


import com.torrent4j.manager.Task;

public class TorrentCheckedEvent extends TorrentEventData {




    public TorrentCheckedEvent(Task task) {
        super(task);

    }

    @Override
    public TorrentEventType getEventType() {
        return TorrentEventType.TORRENT_CHECKED;
    }
}
