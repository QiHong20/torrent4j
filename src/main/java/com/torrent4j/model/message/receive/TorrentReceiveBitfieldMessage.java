package com.torrent4j.model.message.receive;

import com.torrent4j.dht.model.Peer;
import com.torrent4j.enums.PeerMessageTypeEnum;
import lombok.Getter;

public class TorrentReceiveBitfieldMessage extends TorrentReceiveMessage {
    @Getter
    private final byte[] bitfieldData;

    public TorrentReceiveBitfieldMessage(Peer peer, byte[] payload) {
        super(peer, PeerMessageTypeEnum.BITFIELD, payload);
        this.bitfieldData = this.decrypt(payload);
    }
}
