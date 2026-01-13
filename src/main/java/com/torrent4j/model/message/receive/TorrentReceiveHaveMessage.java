package com.torrent4j.model.message.receive;

import com.torrent4j.enums.PeerMessageTypeEnum;
import com.torrent4j.model.Peer;
import com.torrent4j.utils.ByteUtils;
import lombok.Getter;

public class TorrentReceiveHaveMessage extends TorrentReceiveMessage {
    @Getter
    private final int pieceIndex;

    @Override
    public String getChineseDesc() {
        return super.getChineseDesc() + "[" + pieceIndex + "]";
    }

    public TorrentReceiveHaveMessage(Peer peer, byte[] payload) {
        super(peer, PeerMessageTypeEnum.HAVE, payload);
        byte[] decrypt = this.decrypt(payload);
        this.pieceIndex = ByteUtils.bytes2Int(decrypt);
    }
}
