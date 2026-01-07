package com.torrent4j.manager.event;


import com.torrent4j.manager.Task;
import com.torrent4j.model.Peer;
import lombok.Getter;

public class BlockFinishedEvent extends TorrentPeerEvent {

    @Getter
    private final Integer pieceIndex;
    @Getter
    private final Integer blockIndex;


    public BlockFinishedEvent(Peer peer, Task task, Integer pieceIndex, Integer blockIndex) {
        super(task, peer);
        this.blockIndex = blockIndex;
        this.pieceIndex = pieceIndex;
    }

    @Override
    public TorrentEventType getEventType() {
        return TorrentEventType.BLOCK_FINISHED;
    }
}
