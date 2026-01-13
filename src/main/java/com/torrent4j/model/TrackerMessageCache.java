package com.torrent4j.model;

import lombok.Getter;

import java.util.List;

public class TrackerMessageCache {
    @Getter
    private final byte[] infoHash;
    @Getter
    private final Tracker tracker;
    @Getter
    private final List<byte[]> infoHashList;
    @Getter
    private final int action;

    public TrackerMessageCache(byte[] infoHash, Tracker tracker) {
        this.infoHash = infoHash;
        this.tracker = tracker;
        this.infoHashList = null;
        this.action = 1;
    }

    public TrackerMessageCache(List<byte[]> infoHashList, Tracker tracker) {
        this.infoHash = null;
        this.tracker = tracker;
        this.infoHashList = infoHashList;
        this.action = 2;

    }
}
