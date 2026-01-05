package com.torrent4j.model;

import com.torrent4j.utils.NetUtils;
import lombok.Getter;

public class PeerInfo {

    @Getter
    private final String ip;
    @Getter
    private final int port;

    public PeerInfo(Peer peer) {

        this.ip = peer.getIp();
        this.port = peer.getPort();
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
