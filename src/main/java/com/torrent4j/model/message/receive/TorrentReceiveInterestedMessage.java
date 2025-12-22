package com.torrent4j.model.message.receive;

import com.torrent4j.dht.model.Peer;
import com.torrent4j.enums.PeerMessageTypeEnum;

public class TorrentReceiveInterestedMessage extends TorrentReceiveMessage {
    public TorrentReceiveInterestedMessage(Peer peer, byte[] payload) {
        super(peer, PeerMessageTypeEnum.INTERESTED, payload);
    }
}
