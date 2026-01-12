package com.torrent4j.model;

import com.torrent4j.enums.TrackerAnnounceEvent;
import com.torrent4j.manager.Task;
import lombok.Data;

@Data
public class AnnounceRequest {

    private Tracker tracker;
    /**
     * info_hash
     */
    private byte[] infoHash;
    /**
     * downloaded
     */
    private long downloaded;
    /**
     * 上传多少字节
     */
    private long uploaded;
    /**
     * 剩余多少字节
     */
    private long left;
    /**
     * 端口
     */
    private int port;
    /**
     * peer_id
     */
    private byte[] peerId;

    /**
     * 触发事件
     */
    private TrackerAnnounceEvent event;

    public AnnounceRequest(Tracker tracker, Task task) {
        this.tracker = tracker;
        this.infoHash = task.getInfoHashBytes();
        this.peerId = task.getTaskManager().getNodeIdBytes();
        this.port = task.getTaskManager().getPort();
        this.left = task.getLeft();
        this.downloaded = task.getDownload();
        this.uploaded = task.getUpload();
        if (!task.haveTracker(tracker)) {
            this.event = TrackerAnnounceEvent.STARTED;
        }
        //TODO completed事件
    }
}
