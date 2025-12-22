package com.torrent4j.model.message.send;

import com.torrent4j.dht.model.Peer;
import com.torrent4j.enums.PeerMessageTypeEnum;
import com.torrent4j.utils.BEncodeParser;
import com.torrent4j.utils.ByteUtils;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import lombok.extern.slf4j.Slf4j;

import java.util.HashMap;
import java.util.Map;

/**
 * 构建 BEP-0009 规范的 Metadata Reject 消息
 * 用途：拒绝对方的 Metadata 分片请求（无该分片、未获取完整 Metadata、触发限流等）
 * 协议参考：https://www.bittorrent.org/beps/bep_0009.html
 *
 * @return 完整的 BitTorrent 扩展消息 ByteBuf（Netty 发送后自动释放，或调用方手动释放）
 * @throws IllegalArgumentException 非法参数（Peer为空、分片索引为负等）
 */
@Slf4j
public class TorrentMetadataRequestPieceMessage extends TorrentMessage {

    private final int pieceIndex;
    private final int utMetadata;


    public TorrentMetadataRequestPieceMessage(Peer peer, int utMetadata, int pieceIndex) {
        super(peer, PeerMessageTypeEnum.METADATA_EXTENSION);
        this.pieceIndex = pieceIndex;
        this.utMetadata = utMetadata;
        if (pieceIndex < 0) {
            throw new IllegalArgumentException("Rejected piece index must be non-negative");
        }

    }

    @Override
    public ByteBuf toMessage() {
        // -------------------------- 1. 构建请求的 Bencode 数据（BEP-9 规范） --------------------------
        //组装请求数据 参考资料 https://www.bittorrent.org/beps/bep_0009.html

        Map<String, Object> requestData = new HashMap<>();
        // 0 request 1 data  2 reject
        requestData.put("msg_type", 0);
        requestData.put("piece", pieceIndex);
        byte[] requestBody = BEncodeParser.encode(requestData);

        // -------------------------- 2. 封装 BEP-3+BEP-10 消息结构 --------------------------
        // 结构：4字节长度前缀（大端） + 1字节 Type=20（扩展消息） + 1字节 子类型ID + Bencode 负载
        int totalLength = 1 + 1 + requestBody.length; // Type(1) + 子类型(1) + 负载长度

        // 创建 Netty ByteBuf（避免内存泄漏）
        ByteBuf buf = Unpooled.buffer();
        try {
            buf.writeInt(totalLength); // 4字节大端序长度前缀（BEP-3 规则）
            buf.writeByte(20);         // Type=20（BEP-10 扩展消息固定ID）
            buf.writeByte(utMetadata); // 协商好的 ut_metadata 子类型ID（如3）
            buf.writeBytes(requestBody); // Bencode 请求体

            // 发送请求
            log.info("创建 Metadata 分片{}请求 | utMetadata={} | pieceIndex={} | Bencode={} | hex ={}", pieceIndex, utMetadata, pieceIndex, new String(requestBody),
                    ByteUtils.bytes2HexString(ByteUtils.copyByteBuf2Bytes(buf))

            );
            return this.encrypt(buf);
        } catch (Exception e) {
            buf.release(); // 异常时释放 ByteBuf
            log.error("发送 Metadata 分片{}请求失败", pieceIndex, e);
            throw new RuntimeException("Failed to create  metadata piece  request", e);

        }
    }
}
