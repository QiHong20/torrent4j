package com.torrent4j.model.message.receive;

import com.torrent4j.dht.model.Peer;
import com.torrent4j.enums.PeerMessageTypeEnum;

public class TorrentReceiveNotInterestedMessage extends TorrentReceiveMessage {
    public TorrentReceiveNotInterestedMessage(Peer peer, byte[] payload) {
        super(peer, PeerMessageTypeEnum.NOT_INTERESTED, payload);
    }
}
