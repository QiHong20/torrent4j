package com.torrent4j.model.message.send;

import com.torrent4j.enums.PeerMessageTypeEnum;
import com.torrent4j.model.Peer;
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
public class TorrentMetadataPieceMessage extends TorrentMessage {

    private final int pieceIndex;

    private final byte[] pieceData;

    @Override
    public String getChineseDesc() {
        return super.getChineseDesc() + "[metadata piece数据]";
    }


    public TorrentMetadataPieceMessage(Peer peer, int pieceIndex, byte[] pieceData) {
        super(peer, PeerMessageTypeEnum.METADATA_EXTENSION);
        this.pieceIndex = pieceIndex;
        this.pieceData = pieceData;
        if (pieceIndex < 0) {
            throw new IllegalArgumentException("Rejected piece index must be non-negative");
        }

    }

    @Override
    public ByteBuf toMessage() {
        Map<String, Object> map = new HashMap<>();
        map.put("msg_type", 1);
        map.put("piece", pieceIndex);
        map.put("total_size", peer.getMetadataInfo().getMetadataSize());

        byte[] encode = BEncodeParser.encode(map);

        return this.encrypt(Unpooled.buffer(4 + 1 + 1 + pieceData.length + encode.length)
                .writeInt(pieceData.length + 2 + encode.length)
                .writeByte(20)
                .writeByte(peer.getMetadataExtendInfo().getUtMetadata())
                .writeBytes(encode)
                .writeBytes(pieceData));
    }
}
