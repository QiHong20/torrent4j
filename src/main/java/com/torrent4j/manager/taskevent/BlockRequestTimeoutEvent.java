package com.torrent4j.manager.taskevent;

import com.torrent4j.dht.model.Peer;
import com.torrent4j.manager.Task;
import lombok.Getter;

/**
 * 块请求超时事件（发送请求后未收到响应时触发）
 */
public class BlockRequestTimeoutEvent extends TorrentEventData {
    @Getter
    private final Peer peer;
    @Getter
    private final Integer blockIndex;  // 超时的块索引
    @Getter
    private final Integer pieceIndex;  // 对应的分片索引
    @Getter
    private final Long timeoutMs;      // 超时时间（毫秒）
    @Getter
    private final Long requestTimestamp; // 原始请求时间戳

    public BlockRequestTimeoutEvent(Peer peer, Task task, Integer blockIndex, Integer pieceIndex, Long timeoutMs, Long requestTimestamp) {
        super(task);
        this.blockIndex = blockIndex;
        this.pieceIndex = pieceIndex;
        this.timeoutMs = timeoutMs;
        this.peer = peer;
        this.requestTimestamp = requestTimestamp;
    }

    @Override
    public TorrentEventType getEventType() {
        return TorrentEventType.BLOCK_REQUEST_TIMEOUT;
    }
}
