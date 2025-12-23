package com.torrent4j.dht.model;

import com.torrent4j.model.message.send.TorrentMessage;
import io.netty.buffer.ByteBuf;
import lombok.Getter;

public class PeerDisconnectMessage extends TorrentMessage {
    @Getter
    private final Peer peer;

    public PeerDisconnectMessage(Peer peer) {
        super(peer, null);
        this.peer = peer;
    }

    @Override
    public ByteBuf toMessage() {
        return null;
    }
}
