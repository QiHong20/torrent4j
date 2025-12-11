package com.torrent4j.manager.event;

import com.torrent4j.manager.Task;

/**
 * 任务事件 对象
 */
public abstract class TorrentEventData {


    private final Task task;

    public TorrentEventData(Task task) {
        this.task = task;
    }

    public abstract TorrentEventType getEventType();

}
