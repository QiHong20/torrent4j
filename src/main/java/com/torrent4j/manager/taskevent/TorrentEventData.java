package com.torrent4j.manager.taskevent;

import com.torrent4j.manager.Task;
import lombok.Getter;

/**
 * 任务事件 对象
 */
public abstract class TorrentEventData {


    @Getter
    private final Task task;

    public TorrentEventData(Task task) {
        this.task = task;
    }

    public abstract TorrentEventType getEventType();

}
