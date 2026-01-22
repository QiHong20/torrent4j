package com.torrent4j.manager.event;

import com.torrent4j.manager.Task;
import lombok.Getter;

/**
 * 分片下载完成事件（分片包含的所有块均下载完成）
 */
public class TorrentPieceDownloadedEvent extends TorrentEvent {

    @Getter
    private final Integer pieceIndex;  // 分片索引
    @Getter
    private final Integer pieceSize;      // 分片总大小（字节）
    @Getter
    private final Integer totalBlocks; // 该分片包含的总块数
    @Getter
    private final Long downloadDurationMs; // 分片下载总耗时（毫秒）

    public TorrentPieceDownloadedEvent(Task task, Integer pieceIndex, Integer pieceSize, Integer totalBlocks, Long downloadDurationMs) {
        super(task);
        this.pieceIndex = pieceIndex;
        this.pieceSize = pieceSize;
        this.totalBlocks = totalBlocks;
        this.downloadDurationMs = downloadDurationMs;
    }

    @Override
    public TorrentEventType getEventType() {
        return TorrentEventType.PIECE_DOWNLOADED;
    }
}
