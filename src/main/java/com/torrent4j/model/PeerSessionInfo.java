package com.torrent4j.model;

import lombok.Data;

@Data
public class PeerSessionInfo {
    /**
     * 是否被阻塞
     */
    private Boolean isChoked = true;
    /**
     * 是否感兴趣
     */
    private Boolean isInterested = false;
}
