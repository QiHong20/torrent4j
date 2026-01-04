package com.torrent4j.manager.event;


import com.torrent4j.dht.model.Peer;
import com.torrent4j.manager.Task;
import lombok.Getter;

public class BlockFinishedEvent extends TorrentPeerEvent {

    @Getter
    private final Integer pieceIndex;
    @Getter
    private final Integer blockIndex;
    @Getter
    private final Peer peer;


    public BlockFinishedEvent(Peer peer, Task task, Integer pieceIndex, Integer blockIndex) {
        super(task, peer);
        this.blockIndex = blockIndex;
        this.peer = peer;
        this.pieceIndex = pieceIndex;
    }

    @Override
    public TorrentEventType getEventType() {
        return TorrentEventType.BLOCK_FINISHED;
    }
}
