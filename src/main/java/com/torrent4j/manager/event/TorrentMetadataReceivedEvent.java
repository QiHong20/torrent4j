package com.torrent4j.manager.event;


import com.torrent4j.manager.Task;

public class TorrentMetadataReceivedEvent extends TorrentEvent {


    public TorrentMetadataReceivedEvent(Task task) {
        super(task);


    }

    @Override
    public TorrentEventType getEventType() {
        return TorrentEventType.METADATA_RECEIVED;
    }
}
