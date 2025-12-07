package com.torrent4j.dht.model;

import com.torrent4j.manager.MetadataPieceManager;
import com.torrent4j.manager.PieceManager;
import com.torrent4j.model.MetadataInfo;
import com.torrent4j.utils.ByteUtils;
import lombok.Data;

@Data
public class Peer {
    /**
     * 传输的torrent 的fileid
     */
    private final byte[] fileNodeId;
    /**
     * 连接的节点的id
     */
    private byte[] peerId;

    private final String ip;
    private final Integer port;
    /**
     * TOOD get_peers 会返回一个token 做种时需要
     */
    private String token;
    private final String type; // "IPv4" 或 "IPv6"

    /**
     * 外部传进来的一个pieceManager(每个任务一个块管理器
     */
    private PieceManager pieceManager;
    /**
     * 外部传进来的一个metadataPieceManager(每个任务一个元数据块管理器)
     */
    private MetadataPieceManager metadataPieceManager;
    /**
     * 上一次接收时间
     */
    private Long lastReceiveTime;
    /**
     * peer发来的metadata 扩展握手的子类型
     */
    private byte utMetadata = 0;
    /**
     * peer发来的pex扩展握手的子类型
     */
    private byte utPex = 0;

    private int reqq = 10;

    public MetadataInfo getMetaInfo() {
        if (pieceManager != null) {
            return pieceManager.getMetadataInfo();
        }
        return null;
    }

    //TODO 尝试次数
    //TODO 是否已连接


    public Peer(byte[] fileNodeId, String ip, Integer port, String type) {
        this.fileNodeId = fileNodeId;
        this.ip = ip;
        this.port = port;
        this.type = type;
    }

    public static Peer parse(byte[] nodeData, byte[] infoHashBytes) {
        //ipv4
        if (nodeData.length <= 6) {
            String ip = String.format("%d.%d.%d.%d",
                    nodeData[0] & 0xFF, nodeData[1] & 0xFF,
                    nodeData[2] & 0xFF, nodeData[3] & 0xFF);
            int port = ((nodeData[4] & 0xFF) << 8) | (nodeData[5] & 0xFF);
            return new Peer(infoHashBytes, ip, port, "IPv4");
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
            return new Peer(infoHashBytes, ip, port, "IPv6");

        }
    }

    public int compareTo(Peer o) {
        //对比ip和port
        return ip.compareTo(o.getIp()) + port.compareTo(o.getPort());
    }

    public String toString() {
        return String.format("%s:%s,infoHash:%s", ip, port, ByteUtils.bytesToHexString(fileNodeId));
    }

}
