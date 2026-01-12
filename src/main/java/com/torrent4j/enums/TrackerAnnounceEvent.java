package com.torrent4j.enums;

import lombok.Getter;

public enum TrackerAnnounceEvent {
    NONE(0),
    STARTED(2),
    STOPPED(3),
    COMPLETED(1);

    @Getter
    private final int type;

    TrackerAnnounceEvent(int type) {
        this.type = type;
    }
}
