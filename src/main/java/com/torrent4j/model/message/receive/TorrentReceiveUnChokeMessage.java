package com.torrent4j.model.message.receive;

import com.torrent4j.dht.model.Peer;
import com.torrent4j.enums.PeerMessageTypeEnum;

public class TorrentReceiveUnChokeMessage extends TorrentReceiveMessage {
    public TorrentReceiveUnChokeMessage(Peer peer, byte[] payload) {
        super(peer, PeerMessageTypeEnum.UNCHOKE, payload);
    }
}
