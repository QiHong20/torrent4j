package com.torrent4j.model.message.receive;

import com.torrent4j.enums.PeerMessageTypeEnum;
import com.torrent4j.model.Peer;
import com.torrent4j.utils.bencode.DictBEncodeElement;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

/**
 * 构建 BEP-0009 规范的 Metadata Reject 消息
 * 用途：拒绝对方的 Metadata 分片请求（无该分片、未获取完整 Metadata、触发限流等）
 * 协议参考：https://www.bittorrent.org/beps/bep_0009.html
 *
 * @return 完整的 BitTorrent 扩展消息 ByteBuf（Netty 发送后自动释放，或调用方手动释放）
 * @throws IllegalArgumentException 非法参数（Peer为空、分片索引为负等）
 */
@Slf4j
public class TorrentReceiveMetadataRequestPieceMessage extends TorrentReceiveMessage {

    @Getter
    private final int msgType;
    @Getter
    private final int pieceIndex;
    @Getter
    private final DictBEncodeElement infoMap;

    @Override
    public String getChineseDesc() {
        return super.getChineseDesc() + "[piece request]";
    }


    public TorrentReceiveMetadataRequestPieceMessage(Peer peer, byte[] payload, DictBEncodeElement infoMap, int msgType, int pieceIndex) {
        super(peer, PeerMessageTypeEnum.METADATA_EXTENSION, payload);
        this.msgType = msgType;
        this.pieceIndex = pieceIndex;
        this.infoMap = infoMap;
    }
}
