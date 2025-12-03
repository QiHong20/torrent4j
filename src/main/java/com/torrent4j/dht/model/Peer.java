package com.torrent4j.dht.model;

import lombok.Data;

@Data
public class Peer {
    private byte[] fileNodeId;
    private String infoHash;

    private String ip;
    private Integer port;

    public int compareTo(Peer o) {
        //对比ip和port
        return ip.compareTo(o.getIp()) + port.compareTo(o.getPort());
    }

}
