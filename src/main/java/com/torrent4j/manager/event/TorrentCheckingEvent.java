package com.torrent4j.manager.event;


import com.torrent4j.manager.Task;
import lombok.Getter;

public class TorrentCheckingEvent extends TorrentEvent {
    /**
     * 校验进度
     */
    @Getter
    private final double progress;

    public TorrentCheckingEvent(Task task, double progress) {
        super(task);
        this.progress = progress;
    }

    @Override
    public TorrentEventType getEventType() {
        return TorrentEventType.TORRENT_CHECKING;
    }
}
