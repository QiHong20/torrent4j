package com.torrent4j.manager.event;

import com.torrent4j.manager.Task;
import lombok.Getter;

/**
 * 分片校验失败事件（分片整体校验与元数据哈希不匹配）
 */
public class TorrentPieceVerifyFailedEvent extends TorrentEvent {

    @Getter
    private final Integer pieceIndex;  // 分片索引


    public TorrentPieceVerifyFailedEvent(Task task, Integer pieceIndex) {
        super(task);
        this.pieceIndex = pieceIndex;
    }

    @Override
    public TorrentEventType getEventType() {
        return TorrentEventType.PIECE_VERIFY_FAILED;
    }

}
