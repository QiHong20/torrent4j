package com.torrent4j.manager;

import com.torrent4j.dht.model.Peer;
import com.torrent4j.utils.Bencoding;
import com.torrent4j.utils.ByteUtils;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelHandlerContext;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * 描述metainfo的分片管理
 */
@Slf4j
public class MetadataPieceManager {

    private final File savePath;
    /**
     * metainfo大小
     */
    @Getter
    private long metadataSize;

    public MetadataPieceManager(File savePath) {
        this.savePath = savePath;
    }

    public MetadataPieceManager(String savePath) {
        this.savePath = new File(savePath);
    }

    public void setMetadataSize(long metadataSize) {
        this.metadataSize = metadataSize;
    }


    /**
     * 发送 Metadata 分片请求
     *
     * @param ctx        ChannelHandlerContext
     * @param pieceIndex 分片索引（从0开始）
     */
    private void sendMetadataPieceRequest(ChannelHandlerContext ctx, Peer peer, int pieceIndex) {
        // 校验前提条件
        if (peer.getUtMetadata() < 0) {
            log.error("ut_metadata 子类型 ID 未协商，无法发送请求");
            return;
        }
        if (pieceIndex < 0) {
            log.error("分片索引非法：{}", pieceIndex);
            return;
        }

        // -------------------------- 1. 构建请求的 Bencode 数据（BEP-9 规范） --------------------------
        //组装请求数据 参考资料 https://www.bittorrent.org/beps/bep_0009.html

        Map<String, Object> requestData = new HashMap<>();
        // 0 request 1 data  3 reject
        requestData.put("msg_type", 0);
        requestData.put("piece", pieceIndex);
        byte[] requestBody = Bencoding.encode(requestData);

        // -------------------------- 2. 封装 BEP-3+BEP-10 消息结构 --------------------------
        // 结构：4字节长度前缀（大端） + 1字节 Type=20（扩展消息） + 1字节 子类型ID + Bencode 负载
        int totalLength = 1 + 1 + requestBody.length; // Type(1) + 子类型(1) + 负载长度

        // 创建 Netty ByteBuf（避免内存泄漏）
        ByteBuf buf = Unpooled.buffer();
        try {
            buf.writeInt(totalLength); // 4字节大端序长度前缀（BEP-3 规则）
            buf.writeByte(20);         // Type=20（BEP-10 扩展消息固定ID）
            buf.writeByte(peer.getUtMetadata()); // 协商好的 ut_metadata 子类型ID（如3）
            buf.writeBytes(requestBody); // Bencode 请求体

            // 发送请求
            ctx.writeAndFlush(buf);
            log.info("发送 Metadata 分片{}请求 | 子类型ID={} | Bencode={}",
                    pieceIndex, peer.getUtMetadata(), ByteUtils.bytesToHexString(requestBody));
        } catch (Exception e) {
            buf.release(); // 异常时释放 ByteBuf
            log.error("发送 Metadata 分片{}请求失败", pieceIndex, e);
        }
    }
}
