package com.torrent4j.manager.event;

import com.torrent4j.dht.model.Peer;
import lombok.Getter;

/**
 * Peer向本地请求块事件（BT协议上传流程：其他Peer请求本地已下载的块）
 * 触发时机：本地收到Peer发送的 block request 消息时
 */
public class BlockRequestedByPeerEvent extends TorrentPeerEvent {
    @Getter
    private final Peer peer;
    @Getter
    private final Integer blockIndex;  // Peer请求的块索引（分片内的块序号）
    @Getter
    private final Integer pieceIndex;  // Peer请求的分片索引
    @Getter
    private final Integer requestBlockLength; // Peer请求的块大小（字节，需与本地块大小一致）
    @Getter
    private final Long requestTimestamp; // 收到请求的时间戳（用于超时判断）

    /**
     * 构造方法
     *
     * @param peer               发起请求的Peer
     * @param blockIndex         块索引
     * @param pieceIndex         分片索引
     * @param requestBlockLength Peer请求的块大小
     */
    public BlockRequestedByPeerEvent(Peer peer, Integer blockIndex, Integer pieceIndex, Integer requestBlockLength) {
        super(peer.getPieceManager().getTask(), peer);
        this.blockIndex = blockIndex;
        this.peer = peer;
        this.pieceIndex = pieceIndex;
        this.requestBlockLength = requestBlockLength;
        this.requestTimestamp = System.currentTimeMillis();
    }

    @Override
    public TorrentEventType getEventType() {
        return TorrentEventType.BLOCK_REQUESTED_BY_PEER;
    }
}
