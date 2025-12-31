package com.torrent4j.manager.event;

public interface TorrentListener {
    void onTaskEvent(TorrentEvent torrentEventData);
}
