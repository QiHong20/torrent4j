package com.torrent4j.model.message.receive;

import com.torrent4j.dht.model.Peer;
import com.torrent4j.enums.PeerMessageTypeEnum;
import com.torrent4j.utils.ByteUtils;
import lombok.Getter;

public class TorrentReceiveCancelMessage extends TorrentReceiveMessage {
    @Getter
    private final int pieceIndex;

    public TorrentReceiveCancelMessage(Peer peer, byte[] payload) {
        super(peer, PeerMessageTypeEnum.CANCEL, payload);
        byte[] decrypt = this.decrypt(payload);
        this.pieceIndex = ByteUtils.bytes2Int(decrypt);
    }
}
