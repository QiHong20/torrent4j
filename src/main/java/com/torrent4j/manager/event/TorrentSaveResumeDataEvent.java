package com.torrent4j.manager.event;


import com.torrent4j.manager.Task;

public class TorrentSaveResumeDataEvent extends TorrentEvent {


    public TorrentSaveResumeDataEvent(Task task) {
        super(task);

    }

    @Override
    public TorrentEventType getEventType() {
        return TorrentEventType.TORRENT_SAVE_RESUME_DATA;
    }
}
