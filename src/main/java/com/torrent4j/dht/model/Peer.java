package com.torrent4j.dht.model;

import com.torrent4j.utils.ByteUtils;
import lombok.Data;

@Data
public class Peer {
    private byte[] fileNodeId;
    private String infoHash;

    private String ip;
    private Integer port;
    private String type; // "IPv4" 或 "IPv6"


    public static Peer parse(byte[] nodeData, byte[] infoHashBytes) {
        Peer peer = new Peer();
        peer.setInfoHash(ByteUtils.bytesToHexString(infoHashBytes));

        //ipv4
        if (nodeData.length <= 6) {
            String ip = String.format("%d.%d.%d.%d",
                    nodeData[0] & 0xFF, nodeData[1] & 0xFF,
                    nodeData[2] & 0xFF, nodeData[3] & 0xFF);
            int port = ((nodeData[4] & 0xFF) << 8) | (nodeData[5] & 0xFF);
            peer.setIp(ip);
            peer.setPort(port);
            peer.setType("IPv4");

        } else {
            String ip = String.format("%02x%02x:%02x%02x:%02x%02x:%02x%02x:%02x%02x:%02x%02x:%02x%02x:%02x%02x",
                    nodeData[0] & 0xFF, nodeData[1] & 0xFF,  // 第一组(16位)
                    nodeData[2] & 0xFF, nodeData[3] & 0xFF,  // 第二组
                    nodeData[4] & 0xFF, nodeData[5] & 0xFF,  // 第三组
                    nodeData[6] & 0xFF, nodeData[7] & 0xFF,  // 第四组
                    nodeData[8] & 0xFF, nodeData[9] & 0xFF,  // 第五组
                    nodeData[10] & 0xFF, nodeData[11] & 0xFF,  // 第六组
                    nodeData[12] & 0xFF, nodeData[13] & 0xFF,  // 第七组
                    nodeData[14] & 0xFF, nodeData[15] & 0xFF   // 第八组
            );
            int port = ((nodeData[16] & 0xFF) << 8) | (nodeData[17] & 0xFF);
            peer.setIp(ip);
            peer.setPort(port);

            peer.setType("IPv6");
        }
        return peer;
    }

    public int compareTo(Peer o) {
        //对比ip和port
        return ip.compareTo(o.getIp()) + port.compareTo(o.getPort());
    }

    public String toString() {
        return String.format("%s:%s,infoHash:%s", ip, port, infoHash);
    }

}
