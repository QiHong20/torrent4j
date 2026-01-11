package com.torrent4j.model;

import com.torrent4j.enums.TrackerConnectionMode;
import com.torrent4j.enums.TrackerState;
import lombok.Getter;

public class Tracker {

    @Getter
    private final String address;

    private long interval;
    private long minInterval;
    /**
     * 连接id （udpTracker）
     */
    private byte[] connectionId;

    private byte[] trackerId;
    /**
     * 上一次发送的时间
     */
    private long lastSendTime;
    /**
     * 失败原因
     */
    private String failureReason;
    @Getter
    private final TrackerConnectionMode connectionMode;

    @Getter
    private TrackerState state = TrackerState.UNKNOWN;

    public Tracker(String address) {
        this.address = address;
        if (address.startsWith("udp://") || address.startsWith("UDP://")) {
            this.connectionMode = TrackerConnectionMode.Udp;
        } else {
            this.connectionMode = TrackerConnectionMode.Http;
        }
    }
}
