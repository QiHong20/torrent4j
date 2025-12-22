package com.torrent4j.model.message.send;

import com.torrent4j.dht.model.Peer;
import com.torrent4j.enums.PeerMessageTypeEnum;
import com.torrent4j.utils.BEncodeParser;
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
public class TorrentMetadataRejectMessage extends TorrentMessage {

    private final int pieceIndex;


    public TorrentMetadataRejectMessage(Peer peer, int pieceIndex) {
        super(peer, PeerMessageTypeEnum.METADATA_EXTENSION);
        this.pieceIndex = pieceIndex;
        if (pieceIndex < 0) {
            throw new IllegalArgumentException("Rejected piece index must be non-negative");
        }

    }

    @Override
    public ByteBuf toMessage() {
        // 1. 参数校验（避免非法数据）
        if (peer == null || peer.getMetadataExtendInfo() == null) {
            throw new IllegalArgumentException("Peer or its metadata extend info cannot be null");
        }


        // 2. 构建 BEncode 字典（BEP-0009 规定 reject 消息的结构）
        Map<String, Object> map = new HashMap<>();
        map.put("msg_type", 2); // reject 消息固定 msg_type=2（BEP-0009 规范）
        map.put("piece", pieceIndex); // 必须返回对方请求的分片索引，让对方对应

        // 3. BEncode 序列化（复用你的 BEncodeParser，确保标准实现）
        byte[] encode = BEncodeParser.encode(map);

        // 4. 计算长度（和 data 消息逻辑一致，只是无分片数据）
        int extendIdLength = 1; // ut_metadata 扩展ID（1字节）
        int bencodedDictLength = encode.length;
        // 消息长度字段的值 = 扩展ID(1) + BEncode字典长度（无分片数据）
        int messageBodyLength = extendIdLength + bencodedDictLength;
        // 缓冲区总大小 = 4(长度字段) + 1(扩展标识) + 1(扩展ID) + BEncode字典长度
        int bufferSize = 4 + 1 + extendIdLength + bencodedDictLength;

        // 5. 构建完整消息
        ByteBuf message = Unpooled.buffer(bufferSize);
        try {
            message.writeInt(messageBodyLength); // 4字节大端长度（后续所有字节总长度）
            message.writeByte(20); // 扩展协议标识（BEP-0010 固定为20）
            message.writeByte(peer.getMetadataExtendInfo().getUtMetadata()); // 协商的扩展ID
            message.writeBytes(encode); // BEncode 字典（无分片数据，这是 reject 和 data 的核心区别）
            return this.encrypt(message);
        } catch (Exception e) {

            message.release();
            throw new RuntimeException("Failed to create metadata reject message for piece " + pieceIndex, e);
        }
    }
}
