package com.torrent4j.model;

import com.torrent4j.enums.TorrentStatus;
import com.torrent4j.manager.Task;
import lombok.Getter;
import lombok.Setter;

public class TorrentHandle {
    // ============== 核心标识 ==============
    private final String infoHash;      // 种子唯一标识
    private TorrentStatus status;   // 当前状态

    @Setter
    @Getter
    private Task task;

    public TorrentHandle(String infoHash, TorrentStatus status) {
        this.infoHash = infoHash;

        this.status = status;
    }

    /**
     * 暂停任务（停止所有网络活动，但保持状态）
     */
//TODO    public void pause();


}
