package com.torrent4j.model;

import lombok.Getter;

/**
 * 正在请求的分片
 */
public class PendingPieceRequest {
    /**
     * 分片索引
     */
    @Getter
    public final int pieceIndex;

    /**
     * 块索引
     */
    @Getter
    public final int blockOffset;

    /**
     * 块长度
     */
    @Getter
    public final int blockLength;

    public PendingPieceRequest(int pieceIndex, int blockOffset, int blockLength) {
        this.pieceIndex = pieceIndex;
        this.blockOffset = blockOffset;
        this.blockLength = blockLength;
    }
}
