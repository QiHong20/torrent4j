package com.torrent4j.dht.model;

import com.torrent4j.kad.KadNode;
import com.torrent4j.utils.ByteUtils;
import lombok.Getter;

import java.net.InetSocketAddress;
import java.util.Arrays;

/**
 * dht 网络node
 */
public class DhtNode extends KadNode {
    @Getter
    private final String ip;
    @Getter
    private final int port;
    @Getter
    private final String type; // "IPv4" 或 "IPv6"

    private final byte[] nodeData;


    public DhtNode(byte[] nodeId, String ip, int port, String type, byte[] nodeData) {
        super(nodeId);
        this.ip = ip;
        this.port = port;
        this.type = type;
        this.nodeData = nodeData;
    }

    public byte[] toNodeData() {
        return nodeData;
    }

    public static DhtNode parse(byte[] nodeIdData, InetSocketAddress sender) {
        return new DhtNode(
                Arrays.copyOfRange(nodeIdData, 0, 20),
                sender.getAddress().getHostAddress(),
                sender.getPort(),
                "IPv4",
                nodeIdData
        );
    }
    public static DhtNode parse(byte[] nodeData) {
        if (nodeData.length == 26) {
            String ip = String.format("%d.%d.%d.%d",
                    nodeData[20] & 0xFF, nodeData[21] & 0xFF,
                    nodeData[22] & 0xFF, nodeData[23] & 0xFF);
            int port = ((nodeData[24] & 0xFF) << 8) | (nodeData[25] & 0xFF);
            return new DhtNode(
                    Arrays.copyOfRange(nodeData, 0, 20),
                    ip,
                    port,
                    "IPv4",
                    nodeData
            );
        } else {
            String ip = String.format("%02x%02x:%02x%02x:%02x%02x:%02x%02x:%02x%02x:%02x%02x:%02x%02x:%02x%02x",
                    nodeData[20] & 0xFF, nodeData[21] & 0xFF,  // 第一组(16位)
                    nodeData[22] & 0xFF, nodeData[23] & 0xFF,  // 第二组
                    nodeData[24] & 0xFF, nodeData[25] & 0xFF,  // 第三组
                    nodeData[26] & 0xFF, nodeData[27] & 0xFF,  // 第四组
                    nodeData[28] & 0xFF, nodeData[29] & 0xFF,  // 第五组
                    nodeData[30] & 0xFF, nodeData[31] & 0xFF,  // 第六组
                    nodeData[32] & 0xFF, nodeData[33] & 0xFF,  // 第七组
                    nodeData[34] & 0xFF, nodeData[35] & 0xFF   // 第八组
            );
            int port = ((nodeData[36] & 0xFF) << 8) | (nodeData[37] & 0xFF);
            return new DhtNode(
                    Arrays.copyOfRange(nodeData, 0, 20),
                    ip,
                    port,
                    "IPv6",
                    nodeData
            );
        }
    }


    public InetSocketAddress getAddress() {
        return new InetSocketAddress(ip, port);
    }

    public String toString() {
        return "DhtNode{" +
                " ip='" + ip +
                ", port=" + port +
                ", type='" + type +
                ", nodeId='0x" + ByteUtils.bytes2HexString(nodeId.getId())
                + "}";
    }

    public boolean isIpv6() {
        return "IPv6".equalsIgnoreCase(type);
    }

    public boolean isIpv4() {
        return "IPv4".equalsIgnoreCase(type);
    }
}
