package com.torrent4j.manager.taskevent;

import com.torrent4j.dht.model.Peer;
import com.torrent4j.manager.Task;
import lombok.Getter;

/**
 * 块请求事件（向Peer发送块请求时触发）
 */
public class BlockRequestedEvent extends TorrentEventData {

    @Getter
    private final Integer blockIndex;  // 块索引（分片内的块序号）
    @Getter
    private final Integer pieceIndex;  // 分片索引
    @Getter
    private final Peer peer;
    @Getter
    private final Long requestTimestamp; // 请求发送时间戳（用于超时判断）

    public BlockRequestedEvent(Peer peer, Task task, Integer blockIndex, Integer pieceIndex) {
        super(task);
        this.blockIndex = blockIndex;
        this.peer = peer;
        this.pieceIndex = pieceIndex;
        this.requestTimestamp = System.currentTimeMillis();
    }

    @Override
    public TorrentEventType getEventType() {
        return TorrentEventType.BLOCK_REQUESTED;
    }
}
