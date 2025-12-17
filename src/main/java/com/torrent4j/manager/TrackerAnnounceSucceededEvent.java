package com.torrent4j.manager;

import com.torrent4j.manager.taskevent.TorrentEventData;
import com.torrent4j.manager.taskevent.TorrentEventType;
import lombok.Getter;

/**
 * Tracker宣告成功事件（向Tracker发送announce请求并收到响应）
 */
public class TrackerAnnounceSucceededEvent extends TorrentEventData {

    @Getter
    private final String trackerUrl;   // Tracker的URL
    @Getter
    private final Integer peersFound;  // 本次宣告发现的Peer数量
    @Getter
    private final Long nextAnnounceInterval; // 下次宣告的间隔时间（秒）
    @Getter
    private final Integer statusCode;  // Tracker返回的状态码（HTTP状态码）

    public TrackerAnnounceSucceededEvent(Task task, String trackerUrl, Integer peersFound, Long nextAnnounceInterval, Integer statusCode) {
        super(task);
        this.trackerUrl = trackerUrl;
        this.peersFound = peersFound;
        this.nextAnnounceInterval = nextAnnounceInterval;
        this.statusCode = statusCode;
    }

    @Override
    public TorrentEventType getEventType() {
        return TorrentEventType.TRACKER_ANNOUNCE_SUCCEEDED;
    }
}
