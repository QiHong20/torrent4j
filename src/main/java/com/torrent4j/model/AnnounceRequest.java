package com.torrent4j.model;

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
    private TrackerHandler.TrackerAnnounceEvent event;
}
