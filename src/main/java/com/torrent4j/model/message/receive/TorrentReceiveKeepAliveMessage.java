package com.torrent4j.model.message.receive;

import com.torrent4j.enums.PeerMessageTypeEnum;
import com.torrent4j.model.Peer;

public class TorrentReceiveKeepAliveMessage extends TorrentReceiveMessage {
    public TorrentReceiveKeepAliveMessage(Peer peer) {
        super(peer, PeerMessageTypeEnum.KEEP_ALIVE, null);
    }
}
