package com.torrent4j.manager.taskevent;


import com.torrent4j.dht.model.Peer;
import com.torrent4j.manager.Task;
import lombok.Getter;

public class BlockReceivedEvent extends TorrentEventData {

    @Getter
    private final Integer pieceIndex;
    @Getter
    private final Integer blockIndex;
    @Getter
    private final Peer peer;


    public BlockReceivedEvent(Peer peer, Task task, Integer pieceIndex, Integer blockIndex) {
        super(task);
        this.blockIndex = blockIndex;
        this.peer = peer;
        this.pieceIndex = pieceIndex;
    }

    @Override
    public TorrentEventType getEventType() {
        return TorrentEventType.BLOCK_RECEIVED;
    }
}
