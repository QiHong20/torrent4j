package com.torrent4j.model.message.receive;

import com.torrent4j.enums.PeerMessageTypeEnum;
import com.torrent4j.model.Peer;

public class TorrentReceiveChokeMessage extends TorrentReceiveMessage {
    public TorrentReceiveChokeMessage(Peer peer, byte[] payload) {
        super(peer, PeerMessageTypeEnum.CHOKE, payload);
    }
}
