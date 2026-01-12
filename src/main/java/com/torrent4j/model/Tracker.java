package com.torrent4j.model;

import com.torrent4j.enums.TrackerConnectionMode;
import com.torrent4j.enums.TrackerState;
import lombok.Getter;
import lombok.Setter;

import java.net.URI;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

public class Tracker {

    @Getter
    private final String address;
    @Getter
    private final String host;
    @Getter
    private final int port;

    /**
     * 连接间隔（秒）
     */
    @Getter
    @Setter
    private long interval;
    /**
     * 最小连接间隔（秒）
     */
    @Getter
    @Setter
    private long minInterval;
    /**
     * 连接id （udpTracker）
     */
    @Getter
    @Setter
    private byte[] connectionId;


    private byte[] trackerId;
    /**
     * 上一次发送的时间
     */
    @Getter
    @Setter
    private long lastSendTime;
    @Getter
    @Setter
    private long lastReceiveTime;

    @Getter
    @Setter
    private int transactionId;

    /**
     * 失败原因
     */
    private String failureReason;
    @Getter
    private final TrackerConnectionMode connectionMode;

    @Getter
    @Setter
    private TrackerState state = TrackerState.UNKNOWN;

    private final CountDownLatch connectLatch = new CountDownLatch(1);



    public Tracker(String address) {
        this.address = address;
        if (address.startsWith("udp://") || address.startsWith("UDP://")) {
            this.connectionMode = TrackerConnectionMode.Udp;
        } else {
            this.connectionMode = TrackerConnectionMode.Http;
        }

        URI uri = URI.create(address);
        this.host = uri.getHost();
        this.port = uri.getPort();

    }

    public void onConnected(byte[] connectionId) {
        this.connectionId = connectionId;
        this.state = TrackerState.CONNECTED;
        connectLatch.countDown();
    }

    public void waitConnected() throws InterruptedException {
        connectLatch.await(120, TimeUnit.SECONDS);
    }
}
