package com.torrent4j.manager.event;


import com.torrent4j.manager.Task;
import com.torrent4j.model.MetadataInfo;
import lombok.Getter;

public class TorrentMetadataReceivedEvent extends TorrentEvent {

    @Getter
    private final MetadataInfo metadataInfo;

    public TorrentMetadataReceivedEvent(Task task, MetadataInfo metadataInfo) {
        super(task);
        this.metadataInfo = metadataInfo;
    }

    @Override
    public TorrentEventType getEventType() {
        return TorrentEventType.METADATA_RECEIVED;
    }
}
