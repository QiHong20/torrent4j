package com.torrent4j.dht.model;

import com.torrent4j.manager.MetadataPieceManager;
import com.torrent4j.manager.PieceManager;
import com.torrent4j.model.*;
import com.torrent4j.utils.ByteUtils;
import io.netty.channel.Channel;
import lombok.Data;
import lombok.Getter;
import lombok.Setter;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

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
    /**
     * 已下载的字节数 对面下载的，也就是我这边上传给他的
     */
    private long downloaded;
    /**
     * 上传的字节数  对面上传的，也就是我这边下载的
     */
    private long uploaded;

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
     * 网络交互连接
     */
    private Channel channel;

    /**
     * 当前正在请求的pieceIndex+blockIndex的请求时间
     * 15秒则清除
     */
    private ConcurrentHashMap<Long, Long> pieceBlockRequestTimestampMap = new ConcurrentHashMap<>();

//    /**
//     * 当前正在请求的piece
//     */
//    private Piece currentPiece;

    /**
     * 是否支持快速扩展
     * 参考资料 https://www.bittorrent.org/beps/bep_0006.html
     */
    private FastExtendedInfo fastExtendedInfo = new FastExtendedInfo();

    /**
     * 该节点的metadata扩展支持信息
     */
    private MetadataExtendInfo metadataExtendInfo = new MetadataExtendInfo();

    /**
     * 对方节点扩展支持信息
     */
    @Getter
    @Setter
    private PeerExtendedSupportInfo peerExtendedSupportInfo;
    /**
     * 对面的状态
     */
    @Getter
    private final PeerSessionInfo peerSessionInfo = new PeerSessionInfo();
    /**
     * 上一次交互的时间
     */
    private long lifeTime;
    /**
     * 本机的状态
     */
    @Getter
    private final PeerSessionInfo mySessionInfo = new PeerSessionInfo();
    /**
     * 是否握手已完成
     */
    private AtomicBoolean isHandShakeDone = new AtomicBoolean(false);
    /**
     * 是否metadata扩展握手已完成
     */
    private AtomicBoolean isMetadataHandShakeDone = new AtomicBoolean(false);


    /**
     * 请求pieceBlock
     */
    public void onRequestPieceBlock(int pieceIndex, int blockIndex) {
        pieceBlockRequestTimestampMap.put((long) pieceIndex << 32 | blockIndex, System.currentTimeMillis());
    }

    /**
     * 请求pieceBlock完成
     */
    public void onCompleteRequestPieceBlock(int pieceIndex, int blockIndex) {
        pieceBlockRequestTimestampMap.remove((long) pieceIndex << 32 | blockIndex);
    }

    public void checkPieceBlockRequestTimeout() {
        pieceBlockRequestTimestampMap.entrySet().removeIf(entry -> {
            long timestamp = entry.getValue();
            return System.currentTimeMillis() - timestamp > 15 * 1000;
        });
    }

    /**
     * 获取该peer剩余能获取的数量（目前设置了16个并发
     */
    public int getRestPieceBlockRequestCount() {

        int size = 16 - pieceBlockRequestTimestampMap.size();
        return size > 0 ? size : 0;
    }

    public MetadataInfo getMetaInfo() {
        if (metadataPieceManager != null && metadataPieceManager.getMetadataInfo() != null) {
            return metadataPieceManager.getMetadataInfo();
        }

        if (pieceManager != null && pieceManager.getMetadataInfo() != null) {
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
        return String.format("%s:%s,infoHash:%s", ip, port, ByteUtils.bytes2HexString(fileNodeId));
    }

    /**
     * 发送初始化消息 fast扩展 bitfield unchoke interested
     */
    public void sendInitMessage() {
        //TODO 发送bitfield消息

        //TODO 发送fast扩展消息 have none / have all

        //TODO 自身有数据则unchoke

        //TODO 对方有没有的数据则发送interested


    }

}
