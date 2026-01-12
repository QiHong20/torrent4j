package com.torrent4j.model;

import lombok.Data;

import java.util.List;

@Data
public class TrackerScrapeRequest {

    private Tracker tracker;
    /**
     * info_hash
     */
    private List<byte[]> infoHash;

    public TrackerScrapeRequest(Tracker tracker, List<byte[]> infoHash) {
        this.tracker = tracker;
        this.infoHash = infoHash;
    }
}
