package com.torrent4j.model.message.receive;

import com.torrent4j.enums.PeerMessageTypeEnum;
import com.torrent4j.model.Peer;
import com.torrent4j.utils.ByteUtils;
import lombok.Getter;

public class TorrentReceiveAllowFastMessage extends TorrentReceiveMessage {
    @Getter
    private final int pieceIndex;


    @Override
    public String getChineseDesc() {
        return String.format("%s[%d]", getType().getChineseDesc(), pieceIndex);
    }

    public TorrentReceiveAllowFastMessage(Peer peer, byte[] payload) {
        super(peer, PeerMessageTypeEnum.ALLOWED_FAST, payload);
        byte[] decrypt = this.decrypt(payload);
        this.pieceIndex = ByteUtils.bytes2Int(decrypt);
    }
}
