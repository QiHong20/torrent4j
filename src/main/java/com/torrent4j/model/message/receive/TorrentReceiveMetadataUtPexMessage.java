package com.torrent4j.model.message.receive;

import com.torrent4j.enums.PeerMessageTypeEnum;
import com.torrent4j.model.Peer;
import lombok.Getter;

public class TorrentReceiveMetadataUtPexMessage extends TorrentReceiveMessage {
    @Getter
    private final byte[] utPexData;

    @Override
    public String getChineseDesc() {
        return super.getChineseDesc() + "[utPex]";
    }

    public TorrentReceiveMetadataUtPexMessage(Peer peer, byte[] bytes) {
        super(peer, PeerMessageTypeEnum.METADATA_EXTENSION, bytes);
        this.utPexData = this.decrypt(bytes);

    }
}
