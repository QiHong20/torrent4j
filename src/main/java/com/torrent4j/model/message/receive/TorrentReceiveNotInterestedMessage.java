package com.torrent4j.model.message.receive;

import com.torrent4j.enums.PeerMessageTypeEnum;
import com.torrent4j.model.Peer;

public class TorrentReceiveNotInterestedMessage extends TorrentReceiveMessage {
    public TorrentReceiveNotInterestedMessage(Peer peer, byte[] payload) {
        super(peer, PeerMessageTypeEnum.NOT_INTERESTED, payload);
    }
}
