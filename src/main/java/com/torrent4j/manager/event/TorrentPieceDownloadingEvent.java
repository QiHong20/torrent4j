package com.torrent4j.manager.event;

import com.torrent4j.manager.Task;
import lombok.Getter;

/**
 * 分片下载中事件（分片包含的所有块均下载完成）
 */
public class TorrentPieceDownloadingEvent extends TorrentEvent {

    @Getter
    private final Integer pieceIndex;  // 分片索引


    public TorrentPieceDownloadingEvent(Task task, Integer pieceIndex) {
        super(task);
        this.pieceIndex = pieceIndex;
    }


    @Override
    public TorrentEventType getEventType() {
        return TorrentEventType.PIECE_DOWNLOADING;
    }
}
