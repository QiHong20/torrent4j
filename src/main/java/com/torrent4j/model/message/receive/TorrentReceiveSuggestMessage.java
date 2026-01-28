package com.torrent4j.model.message.receive;

import com.torrent4j.enums.PeerMessageTypeEnum;
import com.torrent4j.model.Peer;
import com.torrent4j.utils.ByteUtils;
import lombok.Getter;

public class TorrentReceiveSuggestMessage extends TorrentReceiveMessage {
    @Getter
    private final int pieceIndex;

    @Override
    public String getChineseDesc() {
        return String.format("%s[%d]", type.getChineseDesc(), pieceIndex);

    }

    public TorrentReceiveSuggestMessage(Peer peer, byte[] payload) {
        super(peer, PeerMessageTypeEnum.SUGGEST, payload);

        byte[] decrypt = this.decrypt(payload);
        this.pieceIndex = ByteUtils.bytes2Int(decrypt);
    }
}
