package com.torrent4j.model;

import com.torrent4j.dht.announce.DhtAnnounceManager;
import lombok.Data;

@Data
public class AnnounceDhtNodeInfo {
    private final String ip;
    private final int port;
    private int peerAmount;

    private final long lastAnnounceTime;

    public AnnounceDhtNodeInfo(DhtAnnounceManager.AnnounceDht announceDht) {

        this.ip = announceDht.getIp();
        this.port = announceDht.getPort();
        this.lastAnnounceTime = announceDht.getLastAnnounceTime();
        //TODO 获取该announceDhtNode的peer数量

    }

}
