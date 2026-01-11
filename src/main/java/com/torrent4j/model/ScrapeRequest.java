package com.torrent4j.model;

import lombok.Data;

import java.util.List;

@Data
public class ScrapeRequest {

    private Tracker tracker;
    /**
     * info_hash
     */
    private List<byte[]> infoHash;

    public ScrapeRequest(Tracker tracker, List<byte[]> infoHash) {
        this.tracker = tracker;
        this.infoHash = infoHash;
    }
}
