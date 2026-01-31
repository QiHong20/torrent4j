package com.torrent4j.model;

import lombok.Getter;

@Getter
public class FileProgress {
    private final int fileIndex;
    private final long fileSize;
    private final long downloaded;

    public FileProgress(int fileIndex, long fileSize, long downloaded) {
        this.fileIndex = fileIndex;
        this.fileSize = fileSize;
        this.downloaded = downloaded;
    }

    public double getProgress() {
        if (fileSize == 0) {
            return 0;
        }
        return (double) downloaded / fileSize;
    }


}
