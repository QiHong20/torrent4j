package com.torrent4j.model;

import lombok.Data;

import java.util.BitSet;

@Data
public class FileVerifyResult {
    /**
     * 已有的分片
     */
    private BitSet havePieces;

    /**
     * 请求的分片
     */
    private BitSet requestedPieces;


}
