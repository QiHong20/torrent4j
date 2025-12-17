package com.torrent4j.manager.taskevent;


import com.torrent4j.manager.Task;
import lombok.Getter;

public class TorrentUploadSpeedEvent extends TorrentEventData {

    @Getter
    private final Long uploaded;

    @Getter
    private final Long speed;


    public TorrentUploadSpeedEvent(Task task, Long speed, Long uploaded) {
        super(task);
        this.speed = speed;
        this.uploaded = uploaded;

    }

    @Override
    public TorrentEventType getEventType() {
        return TorrentEventType.UPLOAD_SPEED;
    }
}
