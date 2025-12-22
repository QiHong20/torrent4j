package com.torrent4j.model;

import com.torrent4j.dht.model.PendingPeer;
import io.netty.buffer.ByteBuf;
import lombok.Getter;

public class MseHandshakeMessage {
    @Getter
    private final ByteBuf buf;

    @Getter
    private final byte[] peerId;

    @Getter
    private final PendingPeer pendingPeer;


    public MseHandshakeMessage(ByteBuf buf, byte[] peerId, PendingPeer pendingPeer) {
        this.buf = buf;
        this.peerId = peerId;
        this.pendingPeer = pendingPeer;
    }

    public String getIp() {
        return pendingPeer.getIp();
    }

    public int getPort() {
        return pendingPeer.getPort();
    }

}
