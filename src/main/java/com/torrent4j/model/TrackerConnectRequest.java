package com.torrent4j.model;

import lombok.Data;

@Data
public class TrackerConnectRequest {

    private Tracker tracker;


    public TrackerConnectRequest(Tracker tracker) {
        this.tracker = tracker;
    }
}
