package com.torrent4j.manager.taskevent;


import com.torrent4j.manager.Task;
import lombok.Getter;

public class TorrentDownloadProgressEvent extends TorrentEventData {

    @Getter
    private final Long donwloaded;
    @Getter
    private final Long total;


    public TorrentDownloadProgressEvent(Task task, Long downloaded, Long total) {
        super(task);
        this.donwloaded = downloaded;
        this.total = total;

    }

    @Override
    public TorrentEventType getEventType() {
        return TorrentEventType.DOWNLOAD_PROGRESS;
    }
}
