package com.torrent4j.model;

import com.torrent4j.enums.ConnectionMode;
import com.torrent4j.utils.NetUtils;
import lombok.Getter;

public class PeerInfo {

    @Getter
    private final String ip;
    @Getter
    private final int port;

    private byte[] peerIdBytes;
    /**
     * 下载量 从对面下载的
     */
    private long download = 0;
    /**
     * 上传量 上传给对面的
     */
    private long upload = 0;
    /**
     * 对面总进度
     */
    private double progress;
    /**
     * metadata中的v
     */
    private String name;
    /**
     * 连接模式
     */
    private ConnectionMode connectionMode;


    public PeerInfo(Peer peer) {

        this.ip = peer.getIp();
        this.port = peer.getPort();
        this.peerIdBytes = peer.getPeerId();
        this.connectionMode = peer.getConnectionMode();
        this.name = peer.getMetadataExtendInfo().getV();
        this.progress = peer.getProgress();
    }

    public PeerInfo(byte[] ip, byte[] port) {
        this.ip = NetUtils.convertIp(ip);
        this.port = NetUtils.convertPort(port);
    }

    public PeerInfo(String ip, int port) {
        this.ip = ip;
        this.port = port;
    }

    public boolean isIpv4() {
        return NetUtils.parseIpToBytes(ip).length == 4;
    }

    public boolean isIpv6() {
        return NetUtils.parseIpToBytes(ip).length == 16;
    }

}
