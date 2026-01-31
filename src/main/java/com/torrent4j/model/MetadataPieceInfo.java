package com.torrent4j.model;

import lombok.Data;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@Data
public class MetadataPieceInfo {
    /**
     * 分片索引
     */
    private final int pieceIndex;
    /**
     * 分片数据
     */
    private byte[] pieceData;
    private ConcurrentHashMap<String, Integer> downloadPeers = new ConcurrentHashMap<>();
    //总请求下载次数
    private AtomicInteger downloadCount = new AtomicInteger(0);
    //总上传次数
    private AtomicInteger uploadCount = new AtomicInteger(0);
    private ConcurrentHashMap<String, Integer> uploadPeers = new ConcurrentHashMap<>();
    private boolean isComplete = false;

    public MetadataPieceInfo(int pieceIndex) {
        this.pieceIndex = pieceIndex;
    }
}
