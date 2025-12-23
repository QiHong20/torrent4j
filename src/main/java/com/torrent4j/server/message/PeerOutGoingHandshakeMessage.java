package com.torrent4j.server.message;

import com.torrent4j.dht.model.PendingPeer;
import com.torrent4j.utp.model.UtpConnection;
import io.netty.buffer.ByteBuf;
import lombok.Data;
import lombok.Getter;
import lombok.Setter;

/**
 * 主动发起的握手请求<br>
 * 只会在主动发起握手时产生，被动则直接产生peer对象或者断开连接
 */
@Data
public class PeerOutGoingHandshakeMessage {

    @Getter
    private final ByteBuf buf;

    @Getter
    private final byte[] peerId;

    @Getter
    private final PendingPeer pendingPeer;
    @Getter
    @Setter
    private UtpConnection utpConnection;


    public PeerOutGoingHandshakeMessage(ByteBuf buf, byte[] peerId, PendingPeer pendingPeer) {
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
