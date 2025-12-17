package com.torrent4j.manager.taskevent;


import com.torrent4j.manager.Task;

public class MetadataReceivedEvent extends TorrentEventData {



    public MetadataReceivedEvent(Task task ) {
        super(task);


    }

    @Override
    public TorrentEventType getEventType() {
        return TorrentEventType.METADATA_RECEIVED;
    }
}
