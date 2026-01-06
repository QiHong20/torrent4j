package com.torrent4j.model;

import lombok.Getter;

@Getter
public class FileProgress {
    private final long fileIndex;
    private final long fileSize;
    private final long downloaded;

    public FileProgress(long fileIndex, long fileSize, long downloaded) {
        this.fileIndex = fileIndex;
        this.fileSize = fileSize;
        this.downloaded = downloaded;
    }


}
