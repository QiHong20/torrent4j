package com.torrent4j.manager.event;


import com.torrent4j.manager.Task;
import lombok.Getter;

public class MetadataReceivedEvent extends TorrentEventData {



    public MetadataReceivedEvent(Task task ) {
        super(task);


    }

    @Override
    public TorrentEventType getEventType() {
        return TorrentEventType.METADATA_RECEIVED;
    }
}
