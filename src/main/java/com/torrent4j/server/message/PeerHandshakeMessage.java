package com.torrent4j.server.message;

import com.torrent4j.dht.model.Peer;
import com.torrent4j.dht.model.PendingPeer;
import io.netty.buffer.ByteBuf;
import io.netty.channel.Channel;
import lombok.Data;
import lombok.Getter;

@Data
public class PeerHandshakeMessage {

    @Getter
    private final ByteBuf buf;
    @Getter

    private final byte[] fileNodeId;
    @Getter

    private final byte[] peerId;
    @Getter

    private final String ip;
    @Getter

    private final int port;




    public PeerHandshakeMessage( ByteBuf buf,byte[] fileNodeId, byte[] peerId, String ip, int port) {
        this.buf = buf;
        this.fileNodeId = fileNodeId;
        this.peerId = peerId;
        this.ip = ip;
        this.port = port;
    }
}
