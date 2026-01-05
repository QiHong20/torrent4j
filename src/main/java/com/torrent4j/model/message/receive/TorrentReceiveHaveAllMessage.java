package com.torrent4j.model.message.receive;

import com.torrent4j.enums.PeerMessageTypeEnum;
import com.torrent4j.model.Peer;

public class TorrentReceiveHaveAllMessage extends TorrentReceiveMessage {
    public TorrentReceiveHaveAllMessage(Peer peer, byte[] payload) {
        super(peer, PeerMessageTypeEnum.HAVE_ALL, payload);
    }
}
