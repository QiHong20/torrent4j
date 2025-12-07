package com.torrent4j.dht.model;

import lombok.Data;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@Data
public class MetadataPieceInfo {
    private final int pieceIndex;
    private byte[] pieceData;
    //        private List<String> downloadPeers;
//        private List<String> uploadPeers;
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
