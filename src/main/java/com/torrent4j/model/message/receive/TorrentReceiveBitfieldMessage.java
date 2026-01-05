package com.torrent4j.model.message.receive;

import com.torrent4j.enums.PeerMessageTypeEnum;
import com.torrent4j.model.Peer;
import lombok.Getter;

public class TorrentReceiveBitfieldMessage extends TorrentReceiveMessage {
    @Getter
    private final byte[] bitfieldData;

    public TorrentReceiveBitfieldMessage(Peer peer, byte[] payload) {
        super(peer, PeerMessageTypeEnum.BITFIELD, payload);
        this.bitfieldData = this.decrypt(payload);
    }
}
