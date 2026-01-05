package com.torrent4j.model.message.receive;

import com.torrent4j.enums.PeerMessageTypeEnum;
import com.torrent4j.model.Peer;

public class TorrentReceiveHaveNoneMessage extends TorrentReceiveMessage {
    public TorrentReceiveHaveNoneMessage(Peer peer, byte[] payload) {
        super(peer, PeerMessageTypeEnum.HAVE_NONE, payload);
    }
}
