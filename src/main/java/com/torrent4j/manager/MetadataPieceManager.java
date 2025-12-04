package com.torrent4j.manager;

import lombok.extern.slf4j.Slf4j;

import java.io.File;

/**
 * 描述metainfo的分片管理
 */
@Slf4j
public class MetadataPieceManager {

    private final File savePath;

    public MetadataPieceManager(File savePath) {
        this.savePath = savePath;
    }

    public MetadataPieceManager(String savePath) {
        this.savePath = new File(savePath);
    }
}
