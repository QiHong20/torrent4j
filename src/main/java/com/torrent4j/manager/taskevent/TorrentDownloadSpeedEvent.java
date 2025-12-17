package com.torrent4j.manager.taskevent;


import com.torrent4j.manager.Task;
import lombok.Getter;

public class TorrentDownloadSpeedEvent extends TorrentEventData {

    @Getter
    private final Long donwloaded;
    @Getter
    private final Long total;

    @Getter
    private final Long speed;


    public TorrentDownloadSpeedEvent(Task task, Long speed, Long downloaded, Long total) {
        super(task);
        this.speed = speed;
        this.donwloaded = downloaded;
        this.total = total;

    }

    @Override
    public TorrentEventType getEventType() {
        return TorrentEventType.DOWNLOAD_SPEED;
    }
}
