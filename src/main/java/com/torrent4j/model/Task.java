package com.torrent4j.model;

import com.torrent4j.manager.MetadataPieceManager;
import com.torrent4j.manager.PeersConnectionManager;
import com.torrent4j.manager.PieceManager;
import lombok.Data;
import lombok.Getter;

/**
 * 任务实体
 */
public class Task {

    @Getter
    private final String infoHash;
    /**
     * 元数据
     */
    private MetadataInfo metadataInfo;
    /**
     * piece 管理器
     */
    @Getter
    private final PieceManager pieceManager;

    /**
     * 元数据管理器
     */
    @Getter
    private final MetadataPieceManager metadataPieceManager;

    @Getter
    private final PeersConnectionManager peersConnectionManager;

    public Task(String infoHash, PieceManager pieceManager, MetadataPieceManager metadataPieceManager, PeersConnectionManager peersConnectionManager) {
        this.infoHash = infoHash;
        this.pieceManager = pieceManager;
        pieceManager.setTask( this);
        this.metadataPieceManager = metadataPieceManager;
        metadataPieceManager.setTask( this);
        this.peersConnectionManager = peersConnectionManager;
        peersConnectionManager.setTask( this);

    }
}
