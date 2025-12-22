package com.torrent4j.model.message.receive;

import com.torrent4j.dht.model.Peer;
import com.torrent4j.enums.PeerMessageTypeEnum;
import lombok.Getter;

public class TorrentReceiveMetadataUtPexMessage extends TorrentReceiveMessage {
    @Getter
    private final byte[] utPexData;

    public TorrentReceiveMetadataUtPexMessage(Peer peer, byte[] bytes) {
        super(peer, PeerMessageTypeEnum.METADATA_EXTENSION, bytes);
        this.utPexData = this.decrypt(bytes);

    }
}
