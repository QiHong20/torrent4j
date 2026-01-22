package com.torrent4j.manager.event;

import com.torrent4j.manager.Task;
import lombok.Getter;

/**
 * 分片校验通过事件（分片所有块写入后，整体校验SHA-1通过）
 */
public class TorrentPieceVerifiedEvent extends TorrentEvent {

    @Getter
    private final Integer pieceIndex;  // 分片索引

    public TorrentPieceVerifiedEvent(Task task, Integer pieceIndex) {
        super(task);
        this.pieceIndex = pieceIndex;
    }

    @Override
    public TorrentEventType getEventType() {
        return TorrentEventType.PIECE_VERIFIED;
    }
}
