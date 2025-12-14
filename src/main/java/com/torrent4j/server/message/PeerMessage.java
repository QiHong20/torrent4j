package com.torrent4j.server.message;

import com.torrent4j.dht.model.Peer;
import io.netty.buffer.ByteBuf;
import lombok.Data;
import lombok.Getter;

@Data
public class PeerMessage {
    @Getter
    private final Peer peer;
    @Getter
    private final ByteBuf buf;

    public PeerMessage(Peer peer, ByteBuf buf) {
        this.peer = peer;
        this.buf = buf;
    }
}
