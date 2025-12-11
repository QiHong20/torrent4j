package com.torrent4j.model;

import com.torrent4j.manager.Task;
import com.torrent4j.manager.event.TorrentListener;
import lombok.Setter;

public class TorrentHandle {
    @Setter
    private final Task task;

    public TorrentHandle(Task task) {
        this.task = task;
    }

    public void addListener(TorrentListener listener) {
        this.task.addListener(listener);
    }

    public void removeListener(TorrentListener listener) {
        this.task.removeListener(listener);
    }

    /**
     * 暂停任务（停止所有网络活动，但保持状态）
     */
//TODO    public void pause();


}
