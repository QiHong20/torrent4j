package com.torrent4j.model.message.receive;

import com.torrent4j.enums.PeerMessageTypeEnum;
import com.torrent4j.model.Peer;
import lombok.Getter;

public class TorrentReceiveMetadataRejectMessage extends TorrentReceiveMessage {
    @Getter
    private final Integer pieceIndex;

    @Override
    public String getChineseDesc() {
        return super.getChineseDesc() + "[reject]";
    }

    public TorrentReceiveMetadataRejectMessage(Peer peer, byte[] bytes, Integer pieceIndex) {
        super(peer, PeerMessageTypeEnum.METADATA_EXTENSION, bytes);
        this.pieceIndex = pieceIndex;
    }
}
