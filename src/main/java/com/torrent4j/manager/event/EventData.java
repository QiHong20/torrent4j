package com.torrent4j.manager.event;

import com.torrent4j.manager.taskevent.TorrentEventType;

/**
 * 事件 对象
 */
public abstract class EventData {


    public abstract TorrentEventType getEventType();

}
